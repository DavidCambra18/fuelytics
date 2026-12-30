package com.fuelytics.backend.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.SSLParameters;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.fuelytics.backend.dto.GasStationDTO;
import com.fuelytics.backend.dto.GasStationSearchResponseDTO;
import com.fuelytics.backend.entity.GasStation;
import com.fuelytics.backend.repository.GasStationRepository;
import com.fuelytics.backend.repository.GasStationRepository.Catalog;

import jakarta.annotation.PostConstruct;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.json.JsonMapper;

@Service
public class GasStationService {

    private static final Logger log = LoggerFactory.getLogger(GasStationService.class);
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();
    private static final int REFRESH_ATTEMPTS = 3;
    private static final Duration RETRY_DELAY = Duration.ofSeconds(2);
    private final GasStationRepository repository;
    private final HttpClient httpClient;
    private final String sourceUrl;
    private final Duration requestTimeout;
    private final double defaultRadiusKm;
    private final AtomicReference<CachedStations> cache = new AtomicReference<>(
            new CachedStations(new Catalog(List.of(), null), null, false, ""));

    public GasStationService(
            GasStationRepository repository,
            @Value("${app.gas-stations.source-url:https://energia.serviciosmin.gob.es/ServiciosRESTCarburantes/PreciosCarburantes/EstacionesTerrestres/}") String sourceUrl,
            @Value("${app.gas-stations.radius-km:15}") double defaultRadiusKm,
            @Value("${app.gas-stations.connect-timeout-seconds:80}") long connectTimeoutSeconds,
            @Value("${app.gas-stations.request-timeout-seconds:80}") long requestTimeoutSeconds) {
        this.repository = repository;
        this.sourceUrl = sourceUrl;
        this.defaultRadiusKm = defaultRadiusKm;
        this.requestTimeout = Duration.ofSeconds(requestTimeoutSeconds);
        SSLParameters sslParameters = new SSLParameters();
        sslParameters.setProtocols(new String[] { "TLSv1.2" });
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(connectTimeoutSeconds))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .version(HttpClient.Version.HTTP_1_1)
                .sslParameters(sslParameters)
                .build();
    }

    @PostConstruct
    void restoreCatalog() {
        try {
            Catalog saved = repository.loadActive();
            if (!saved.stations().isEmpty()) {
                cache.set(new CachedStations(saved, saved.modifiedAt(), false, ""));
                log.info("Restored {} gas stations from PostgreSQL", saved.stations().size());
            }
        } catch (RuntimeException error) {
            log.error("Cannot restore gas stations. Check the gas_stations migration.", error);
        }
    }

    @Scheduled(initialDelayString = "${app.gas-stations.initial-delay-ms:1000}",
            fixedDelayString = "${app.gas-stations.refresh-ms:1800000}")
    public void scheduledRefresh() {
        refreshCache();
    }

    public GasStationSearchResponseDTO findStations(
            String municipio,
            String provincia,
            Double lat,
            Double lng,
            Double radiusKm,
            String fuelType) {

        CachedStations cached = cache.get();
        String normalizedFuel = normalizeFuelType(fuelType);
        double effectiveRadiusKm = radiusKm != null && radiusKm > 0 ? radiusKm : defaultRadiusKm;

        List<GasStationDTO> stations = cached.catalog().stations().stream()
                .filter(GasStation::hasCoordinates)
                // Cheap latitude bound before the exact great-circle calculation.
                .filter(s -> lat == null || lng == null || Math.abs(s.latitude() - lat) <= effectiveRadiusKm / 110.0)
                .filter(s -> s.priceFor(normalizedFuel) != null)
                .map(station -> toDto(station, normalizedFuel, lat, lng))
                .filter(dto -> matchesArea(dto, municipio, provincia))
                .filter(dto -> matchesRadius(dto, effectiveRadiusKm))
                .sorted(Comparator
                        .comparing(GasStationDTO::price, Comparator.nullsLast(Double::compareTo))
                        .thenComparing(GasStationDTO::distanceKm, Comparator.nullsLast(Double::compareTo))
                        .thenComparing(GasStationDTO::name, Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();

        return new GasStationSearchResponseDTO(
                normalizedFuel,
                buildAreaLabel(municipio, provincia, lat, lng),
                effectiveRadiusKm,
                cached.updatedAt(),
                cached.ready(),
                cached.lastError(),
                stations.size(),
                stations);
    }

    public void refreshCache() {
        List<GasStation> stations;

        for (int attempt = 1; ; attempt++) {
            try {
                stations = fetchStations();
                break;
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                keepPreviousCache("La actualización fue interrumpida");
                return;
            } catch (IOException | RuntimeException error) {
                log.warn("Gas station refresh attempt {}/{} failed: {}", attempt, REFRESH_ATTEMPTS,
                        error.getMessage());

                if (attempt == REFRESH_ATTEMPTS) {
                    keepPreviousCache("No se pudo actualizar la fuente de precios");
                    return;
                }
                try {
                    Thread.sleep(RETRY_DELAY.toMillis());
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    keepPreviousCache("La actualización fue interrumpida");
                    return;
                }
            }
        }

        try {
            Catalog saved = repository.synchronize(cache.get().catalog(), stations);
            cache.set(new CachedStations(saved, Instant.now(), true, ""));
            log.info("Synchronized {} gas stations", saved.stations().size());
        } catch (DataAccessException error) {
            log.error("Cannot persist gas stations. Check the gas_stations migration.", error);
            // Keep the map usable on a fresh instance while the database is unavailable.
            if (cache.get().catalog().modifiedAt() == null) {
                cache.set(new CachedStations(new Catalog(stations, null), Instant.now(), true, ""));
            } else {
                keepPreviousCache("No se pudo guardar el catálogo de gasolineras");
            }
        } catch (RuntimeException error) {
            log.error("Cannot synchronize gas stations", error);
            keepPreviousCache("No se pudo guardar el catálogo de gasolineras");
        }
    }

    private List<GasStation> fetchStations() throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(sourceUrl))
                .timeout(requestTimeout)
                .GET()
                .header("Accept", "application/json")
                .header("User-Agent", "Fuelytics/1.0")
                .build();
        HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());

        try (InputStream payload = response.body()) {
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("La API pública respondió con estado " + response.statusCode());
            }

            List<GasStation> stations = parseStations(payload);
            if (stations.stream().noneMatch(s -> s.hasCoordinates() && !s.prices().isEmpty())) {
                throw new IllegalArgumentException("La lista no contiene estaciones con ubicación y precios");
            }
            return stations;
        }
    }

    private void keepPreviousCache(String message) {
        CachedStations previous = cache.get();
        cache.set(new CachedStations(previous.catalog(), previous.updatedAt(), false, message));
        log.warn("Unable to refresh gas station cache: {}", message);
    }

    static List<GasStation> parseStations(String payload) {
        if (payload == null || payload.isBlank()) {
            throw new IllegalArgumentException("La API pública devolvió una respuesta vacía");
        }

        return parseStations(new ByteArrayInputStream(payload.getBytes(StandardCharsets.UTF_8)));
    }

    private static List<GasStation> parseStations(InputStream payload) {
        List<GasStation> stations = new ArrayList<>();
        var ids = new HashSet<String>();
        try (JsonParser parser = JSON_MAPPER.createParser(payload)) {
            if (parser.nextToken() != JsonToken.START_OBJECT) {
                throw new IllegalArgumentException("La respuesta no es un objeto");
            }
            while (parser.nextToken() == JsonToken.PROPERTY_NAME) {
                String key = parser.currentName();
                JsonToken value = parser.nextToken();
                if ("ResultadoConsulta".equals(key) && !"OK".equalsIgnoreCase(parser.getValueAsString())) {
                    throw new IllegalArgumentException("El Ministerio no ha devuelto un catálogo válido");
                }
                if (!"ListaEESSPrecio".equals(key)) {
                    parser.skipChildren();
                    continue;
                }
                if (value != JsonToken.START_ARRAY) {
                    throw new IllegalArgumentException("La lista de estaciones no tiene un formato válido");
                }
                while (parser.nextToken() == JsonToken.START_OBJECT) {
                    Map<String, String> fields = new HashMap<>();
                    while (parser.nextToken() == JsonToken.PROPERTY_NAME) {
                        String field = parser.currentName();
                        parser.nextToken();
                        fields.put(field, parser.getValueAsString(""));
                        parser.skipChildren();
                    }
                    GasStation station = fromFields(fields);
                    if (!ids.add(station.externalId())) {
                        throw new IllegalArgumentException("La respuesta contiene un IDEESS duplicado");
                    }
                    stations.add(station);
                }
                if (parser.currentToken() != JsonToken.END_ARRAY) {
                    throw new IllegalArgumentException("La lista de estaciones está incompleta");
                }
            }
            if (stations.isEmpty() || parser.currentToken() != JsonToken.END_OBJECT || parser.nextToken() != null) {
                throw new IllegalArgumentException("No se recibió un catálogo completo");
            }
            return stations;
        } catch (IllegalArgumentException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalArgumentException("No se pudo interpretar la respuesta de gasolineras", error);
        }
    }

    private static GasStation fromFields(Map<String, String> fields) {
        Map<String, Double> prices = new HashMap<>();
        fields.forEach((field, value) -> {
            if (field.startsWith("Precio ") && !value.isBlank()) {
                prices.put(field.substring("Precio ".length()), parseDouble(value));
            }
        });
        return new GasStation(
                fields.getOrDefault("IDEESS", "").trim(),
                fields.getOrDefault("Rótulo", ""),
                fields.getOrDefault("Dirección", ""),
                fields.getOrDefault("C.P.", ""),
                fields.getOrDefault("Localidad", ""),
                fields.getOrDefault("Municipio", ""),
                fields.getOrDefault("IDMunicipio", ""),
                fields.getOrDefault("Provincia", ""),
                fields.getOrDefault("IDProvincia", ""),
                fields.getOrDefault("IDCCAA", ""),
                parseDouble(fields.get("Latitud")),
                parseDouble(fields.get("Longitud (WGS84)")),
                fields.getOrDefault("Horario", ""),
                fields.getOrDefault("Margen", ""),
                fields.getOrDefault("Tipo Venta", ""),
                prices);
    }

    private static Double parseDouble(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        double parsed = Double.parseDouble(value.replace(',', '.'));
        if (!Double.isFinite(parsed)) {
            throw new IllegalArgumentException("Valor numérico no válido");
        }
        return parsed;
    }

    static GasStationDTO toDto(GasStation station, String fuelType, Double lat, Double lng) {
        return new GasStationDTO(
                station.externalId(), station.name(), station.name(), station.address(), station.postalCode(),
                station.municipality(), station.municipalityId(), station.province(), station.provinceId(),
                station.latitude(), station.longitude(), station.schedule(), station.margin(), fuelType,
                labelFor(fuelType), station.priceFor(fuelType), distanceTo(station, lat, lng));
    }

    private static Double distanceTo(GasStation station, Double userLat, Double userLng) {
        if (userLat == null || userLng == null) {
            return null;
        }

        double earthRadiusKm = 6371.0;
        double dLat = Math.toRadians(userLat - station.latitude());
        double dLng = Math.toRadians(userLng - station.longitude());
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(station.latitude())) * Math.cos(Math.toRadians(userLat))
                        * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return earthRadiusKm * c;
    }

    private static String labelFor(String fuelType) {
        return switch (fuelType) {
            case "dieselPremium" -> "Diésel premium";
            case "gasoline95" -> "Gasolina 95";
            case "gasoline98" -> "Gasolina 98";
            case "glp" -> "GLP";
            case "gnc" -> "GNC";
            case "gnl" -> "GNL";
            case "biodiesel" -> "Biodiésel";
            case "bioethanol" -> "Bioetanol";
            default -> "Diésel";
        };
    }

    private boolean matchesArea(GasStationDTO station, String municipio, String provincia) {
        return matchesValue(station.municipality(), station.municipalityId(), municipio)
                && matchesValue(station.province(), station.provinceId(), provincia);
    }

    private boolean matchesRadius(GasStationDTO dto, double radiusKm) {
        if (dto.distanceKm() == null) {
            return true;
        }

        return dto.distanceKm() <= radiusKm;
    }

    private boolean matchesValue(String name, String id, String filter) {
        if (filter == null || filter.isBlank()) {
            return true;
        }

        String normalizedFilter = normalize(filter);
        return normalize(name).equals(normalizedFilter)
                || normalize(id).equals(normalizedFilter)
                || normalize(name).contains(normalizedFilter);
    }

    private String buildAreaLabel(String municipio, String provincia, Double lat, Double lng) {
        if (municipio != null && !municipio.isBlank() && provincia != null && !provincia.isBlank()) {
            return municipio + ", " + provincia;
        }

        if (municipio != null && !municipio.isBlank()) {
            return municipio;
        }

        if (provincia != null && !provincia.isBlank()) {
            return provincia;
        }

        if (lat != null && lng != null) {
            return String.format(Locale.ROOT, "%.4f, %.4f", lat, lng);
        }

        return "Centro del mapa";
    }

    private String normalizeFuelType(String fuelType) {
        String normalized = normalize(fuelType);

        if (normalized.equals("dieselpremium") || normalized.equals("diesel_premium")
                || normalized.equals("gasoleo premium")) {
            return "dieselPremium";
        }

        if (normalized.contains("98")) {
            return "gasoline98";
        }

        if (normalized.contains("95")) {
            return "gasoline95";
        }

        if (normalized.equals("glp") || normalized.equals("gases licuados del petroleo")) {
            return "glp";
        }

        if (normalized.equals("gnc") || normalized.equals("gas natural comprimido")) {
            return "gnc";
        }

        if (normalized.equals("gnl") || normalized.equals("gas natural licuado")) {
            return "gnl";
        }

        if (normalized.equals("biodiesel")) {
            return "biodiesel";
        }

        if (normalized.equals("bioetanol") || normalized.equals("bioethanol")) {
            return "bioethanol";
        }

        return "diesel";
    }

    private String normalize(String value) {
        if (value == null) {
            return "";
        }

        String withoutAccents = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");

        return withoutAccents.toLowerCase(Locale.ROOT).trim();
    }

    private record CachedStations(Catalog catalog, Instant updatedAt, boolean ready, String lastError) {
    }
}
