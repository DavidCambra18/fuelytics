package com.fuelytics.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.fuelytics.backend.entity.GasStation;
import com.fuelytics.backend.repository.GasStationRepository;

class GasStationServiceTest {

    private GasStation station;

    @BeforeEach
    void setUp() {
        station = GasStationService.parseStations(responseBody()).get(0);
    }

    @ParameterizedTest
    @CsvSource({
            "diesel, 1.501, Diésel",
            "dieselPremium, 1.612, Diésel premium",
            "gasoline95, 1.623, Gasolina 95",
            "gasoline98, 1.734, Gasolina 98",
            "glp, 0.945, GLP",
            "gnc, 1.056, GNC",
            "gnl, 1.167, GNL",
            "biodiesel, 1.278, Biodiésel",
            "bioethanol, 1.389, Bioetanol"
    })
    void readsEverySupportedPriceFromTheMinistryPayload(String fuelType, double expectedPrice, String expectedLabel) {
        var result = GasStationService.toDto(station, fuelType, 40.4168, -3.7038);

        assertEquals(expectedPrice, result.price(), 0.0001);
        assertEquals(expectedLabel, result.fuelLabel());
    }

    @Test
    void catalogIncludesUnmappedStationsAndPricesOutsideTheMapFilters() {
        var station = GasStationService.parseStations("""
                {"ListaEESSPrecio":[{"IDEESS":"42","Precio Hidrogeno":"9,850","Precio Gasoleo A":""}]}
                """).get(0);
        assertEquals(9.85, station.prices().get("Hidrogeno"));
        assertFalse(station.hasCoordinates());
        assertFalse(station.prices().containsKey("Gasoleo A"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}", "{\"ListaEESSPrecio\":[]}", "{\"ListaEESSPrecio\":[{}]}",
            "{\"ListaEESSPrecio\":[{\"IDEESS\":\"1\"},{\"IDEESS\":\"1\"}]}",
            "{\"ListaEESSPrecio\":[{\"IDEESS\":\"1\"}]",
            "{\"ListaEESSPrecio\":[{\"IDEESS\":\"1\"}],\"ResultadoConsulta\":\"ERROR\"}"
    })
    void rejectsUnusableFeedsBeforeUpdatingTheCatalog(String payload) {
        assertThrows(IllegalArgumentException.class, () -> GasStationService.parseStations(payload));
    }

    @Test
    void mapCanUseThePersistedCatalogBeforeTheFirstDownload() {
        var repository = mock(GasStationRepository.class);
        var previous = Instant.parse("2026-03-05T10:00:00Z");
        when(repository.loadActive()).thenReturn(new GasStationRepository.Catalog(List.of(station), previous));
        var service = new GasStationService(repository, "http://localhost", 15, 1, 1);
        service.restoreCatalog();
        var response = service.findStations("Madrid", null, 40.4168, -3.7038, 1.0, "diesel");
        assertFalse(response.sourceReady());
        assertEquals(previous, response.updatedAt());
        assertEquals(1, response.total());
        assertEquals("1", response.stations().get(0).id());
        assertEquals(1.501, response.stations().get(0).price());
    }

    private String responseBody() {
        return """
                {
                  "ListaEESSPrecio": [
                    {
                      "IDEESS": "1",
                      "Rótulo": "FUELYTICS TEST",
                      "Dirección": "CALLE PRUEBA, 1",
                      "C.P.": "28001",
                      "Municipio": "MADRID",
                      "IDMunicipio": "28079",
                      "Provincia": "MADRID",
                      "IDProvincia": "28",
                      "Latitud": "40,4168",
                      "Longitud (WGS84)": "-3,7038",
                      "Horario": "L-D: 24H",
                      "Margen": "D",
                      "Precio Gasoleo A": "1,501",
                      "Precio Gasoleo Premium": "1,612",
                      "Precio Gasolina 95 E5": "1,623",
                      "Precio Gasolina 98 E5": "1,734",
                      "Precio Gases licuados del petróleo": "0,945",
                      "Precio Gas Natural Comprimido": "1,056",
                      "Precio Gas Natural Licuado": "1,167",
                      "Precio Biodiesel": "1,278",
                      "Precio Bioetanol": "1,389"
                    }
                  ]
                }
                """;
    }
}
