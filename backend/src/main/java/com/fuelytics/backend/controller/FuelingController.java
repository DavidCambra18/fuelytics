package com.fuelytics.backend.controller;

import java.security.Principal;
import java.util.List;

import org.springframework.web.bind.annotation.*;

import com.fuelytics.backend.dto.FuelingDTO;
import com.fuelytics.backend.dto.FuelingResponseDTO;
import com.fuelytics.backend.service.FuelingService;
import com.fuelytics.backend.service.FuelStationService;
import com.fuelytics.backend.repository.FuelStationRepository.Match;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/fuelings")
public class FuelingController {

    private final FuelingService fuelingService;
    private final FuelStationService stations;

    public FuelingController(FuelingService fuelingService, FuelStationService stations) {
        this.fuelingService = fuelingService;
        this.stations = stations;
    }

    @GetMapping("/stations")
    public FuelStationService.Options stationOptions(@RequestParam(defaultValue = "false") boolean charging,
            Principal principal) {
        return stations.options(principal.getName(), charging);
    }

    @PostMapping("/stations/search")
    public List<Match> searchStations(@Valid @RequestBody FuelStationService.Search input) {
        return stations.search(input);
    }

    @PostMapping
    public FuelingResponseDTO createFueling(
            @Valid @RequestBody FuelingDTO dto,
            Principal principal) {

        return fuelingService.createFueling(
                dto,
                principal.getName());
    }

    @GetMapping("/vehicle/{vehicleId}")
    public List<FuelingResponseDTO> getVehicleFuelings(
            @PathVariable Integer vehicleId,
            Principal principal) {

        return fuelingService.getVehicleFuelings(
                vehicleId,
                principal.getName());
    }

        @PutMapping("/{fuelingId}")
        public FuelingResponseDTO updateFueling(
            @PathVariable Integer fuelingId,
            @Valid @RequestBody FuelingDTO dto,
            Principal principal) {

        return fuelingService.updateFueling(
            fuelingId,
            dto,
            principal.getName());
        }

        @DeleteMapping("/{fuelingId}")
        public void deleteFueling(
            @PathVariable Integer fuelingId,
            Principal principal) {

        fuelingService.deleteFueling(
            fuelingId,
            principal.getName());
        }
}
