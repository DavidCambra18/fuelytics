package com.fuelytics.backend.service;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.fuelytics.backend.dto.FuelingDTO;
import com.fuelytics.backend.entity.FuelEntry;
import com.fuelytics.backend.entity.FuelStation;
import com.fuelytics.backend.entity.enums.FuelType;
import com.fuelytics.backend.repository.FuelStationRepository;
import com.fuelytics.backend.repository.FuelStationRepository.Match;

import jakarta.validation.constraints.Size;

@Service
public class FuelStationService {
    public record Options(List<FuelStation> recent, List<String> brands) {}
    public record Search(@Size(max = 100) String query, Double latitude, Double longitude) {}

    private final FuelStationRepository stations;

    public FuelStationService(FuelStationRepository stations) {
        this.stations = stations;
    }

    private static List<String> brands(boolean charging) {
        return charging ? FuelStation.CHARGING_BRANDS : FuelStation.BRANDS;
    }

    public Options options(String email, boolean charging) {
        return new Options(stations.recent(email, charging), brands(charging));
    }

    public List<Match> search(Search input) {
        Double lat = input.latitude();
        Double lng = input.longitude();
        if (lat != null || lng != null) {
            if (lat == null || lng == null || !Double.isFinite(lat) || Math.abs(lat) > 90
                    || !Double.isFinite(lng) || Math.abs(lng) > 180) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ubicación no válida");
            }
            return stations.nearby(lat, lng);
        }
        String text = Normalizer.normalize(input.query() == null ? "" : input.query(), Normalizer.Form.NFD)
                .toLowerCase(Locale.ROOT).replaceAll("\\p{M}+", "")
                .replaceAll("[^a-z0-9]+", " ").strip();
        if (text.length() < 2) {
            return List.of();
        }
        return stations.search(text, Arrays.stream(text.split(" ")).distinct()
                .map(term -> "%" + term + "%").toArray(String[]::new));
    }

    void apply(FuelEntry entry, FuelingDTO dto) {
        boolean charging = dto.getFuelType() == FuelType.electricity;
        boolean switched = entry.getFuelType() != null && (entry.getFuelType() == FuelType.electricity) != charging;
        if (!dto.hasStation() && !switched) {
            return; // Older clients omit the field. An explicit null clears the selection.
        }
        var input = dto.getStation();
        if (input == null) {
            entry.setStation(null);
        } else if (input.id() != null) {
            if (charging) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica un punto de recarga");
            }
            if (entry.getStation() != null && input.id().equals(entry.getStation().id())) {
                return; // Preserve the original label even when the station has closed or changed hands.
            }
            entry.setStation(stations.findActive(input.id()).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.BAD_REQUEST, "La gasolinera ya no está disponible. Elige otra o introdúcela a mano.")));
        } else {
            String name = input.name() == null ? "" : input.name().strip();
            if (name.isBlank() || name.codePoints().anyMatch(Character::isISOControl)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica el nombre del establecimiento");
            }
            if (input.brand() != null && !brands(charging).contains(input.brand())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona una marca de la lista");
            }
            entry.setStation(new FuelStation(null, name, null, null, input.brand()));
        }
    }
}
