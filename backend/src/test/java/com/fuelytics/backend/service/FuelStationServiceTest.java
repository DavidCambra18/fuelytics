package com.fuelytics.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.fuelytics.backend.dto.FuelingDTO;
import com.fuelytics.backend.entity.FuelEntry;
import com.fuelytics.backend.entity.FuelStation;
import com.fuelytics.backend.entity.enums.FuelType;
import com.fuelytics.backend.repository.FuelStationRepository;

class FuelStationServiceTest {
    private final FuelStationRepository repository = mock(FuelStationRepository.class);
    private final FuelStationService service = new FuelStationService(repository);
    private final FuelEntry entry = new FuelEntry();
    private final FuelingDTO dto = new FuelingDTO();

    @Test void locationBearingLabelsAndArbitraryManualNamesAreNeverPublicBrands() {
        assertNull(FuelStation.fromCatalog(1L, "Repsol · Calle Real 1", "", "").brand());
        dto.setFuelType(FuelType.diesel);
        dto.setStation(new FuelingDTO.StationInput(null, "Mi estación", "Calle Real 1"));
        assertThrows(ResponseStatusException.class, () -> service.apply(entry, dto));
        dto.setStation(new FuelingDTO.StationInput(null, "  ", null));
        assertThrows(ResponseStatusException.class, () -> service.apply(entry, dto));
        dto.setStation(new FuelingDTO.StationInput(null, "  Calle Real 1  ", null));
        service.apply(entry, dto);
        assertEquals("Calle Real 1", entry.getStation().name());
        assertNull(entry.getStation().brand());
        verifyNoInteractions(repository);
    }

    @Test void hybridSwitchesBetweenPrivateChargingPointsAndCatalogStations() {
        dto.setFuelType(FuelType.electricity);
        dto.setStation(new FuelingDTO.StationInput(1L, null, null));
        assertThrows(ResponseStatusException.class, () -> service.apply(entry, dto));
        dto.setStation(new FuelingDTO.StationInput(null, "Casa", "Tesla"));
        service.apply(entry, dto);
        assertEquals("Casa", entry.getStation().name());
        entry.setFuelType(FuelType.electricity);
        var legacy = new FuelingDTO();
        legacy.setFuelType(FuelType.diesel);
        service.apply(entry, legacy);
        assertNull(entry.getStation());

        var station = FuelStation.fromCatalog(1L, "Repsol", "Calle Real", "León");
        when(repository.findActive(1L)).thenReturn(Optional.of(station));
        dto.setFuelType(FuelType.diesel);
        dto.setStation(new FuelingDTO.StationInput(1L, "Otra", "Shell"));
        service.apply(entry, dto);
        assertEquals(station, entry.getStation());
    }
}
