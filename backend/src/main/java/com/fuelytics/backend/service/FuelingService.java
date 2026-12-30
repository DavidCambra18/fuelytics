package com.fuelytics.backend.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fuelytics.backend.dto.FuelingDTO;
import com.fuelytics.backend.dto.FuelingResponseDTO;
import com.fuelytics.backend.entity.FuelEntry;
import com.fuelytics.backend.entity.User;
import com.fuelytics.backend.entity.Vehicle;
import com.fuelytics.backend.repository.FuelingRepository;
import com.fuelytics.backend.repository.UserRepository;
import com.fuelytics.backend.repository.VehicleRepository;
import com.fuelytics.backend.entity.enums.FuelType;
import com.fuelytics.backend.entity.enums.VehicleEnergyType;

@Service
public class FuelingService {

    private final FuelingRepository fuelingRepository;
    private final VehicleRepository vehicleRepository;
    private final UserRepository userRepository;
    private final BadgeService badgeService;
    private final ConsumptionCalculator consumptionCalculator;
    private final FuelStationService stationService;

    public FuelingService(
            FuelingRepository fuelingRepository,
            VehicleRepository vehicleRepository,
            UserRepository userRepository,
            BadgeService badgeService,
            ConsumptionCalculator consumptionCalculator,
            FuelStationService stationService) {

        this.fuelingRepository = fuelingRepository;
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
        this.badgeService = badgeService;
        this.consumptionCalculator = consumptionCalculator;
        this.stationService = stationService;
    }

    @Transactional
    public FuelingResponseDTO createFueling(FuelingDTO dto, String email) {

        User user = userRepository.findByEmailForUpdate(email);

        Vehicle vehicle = vehicleRepository.findByIdForUpdate(dto.getVehicleId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Vehicle not found"));

        if (!vehicle.getUser().getId().equals(user.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Forbidden");
        }

        validateFuelCompatibility(vehicle.getVehicleEnergyType(), dto.getFuelType());

        FuelEntry fuelEntry = new FuelEntry();
        stationService.apply(fuelEntry, dto);

        fuelEntry.setVehicle(vehicle);
        fuelEntry.setDate(dto.getDate());
        fuelEntry.setOdometer(dto.getOdometer());
        fuelEntry.setRefueling(dto.getRefueling());
        fuelEntry.setFuelType(dto.getFuelType());
        fuelEntry.setDistance(dto.getDistance());
        fuelEntry.setLiters(dto.getLiters());
        fuelEntry.setPriceTotal(dto.getPriceTotal());

        fuelEntry.setPricePerLiter(unitPrice(dto));

        fuelEntry.setDrivingType(dto.getDrivingType());
        fuelEntry.setTireType(dto.getTireType());

        fuelEntry.setHighway(dto.getHighway() != null ? dto.getHighway() : false);
        fuelEntry.setCity(dto.getCity() != null ? dto.getCity() : false);
        fuelEntry.setRoad(dto.getRoad() != null ? dto.getRoad() : false);
        fuelEntry.setAc(dto.getAc() != null ? dto.getAc() : false);
        fuelEntry.setTrailer(dto.getTrailer() != null ? dto.getTrailer() : false);
        fuelEntry.setHeating(dto.getHeating() != null ? dto.getHeating() : false);

        fuelEntry.setBoardConsumption(dto.getBoardConsumption());
        fuelEntry.setAverageSpeed(dto.getAverageSpeed());
        fuelEntry.setDrivingMinutes(dto.getDrivingMinutes());
        fuelEntry.setNotes(dto.getNotes());

        FuelEntry saved = fuelingRepository.save(fuelEntry);

        updateVehicleAverages(vehicle);

        badgeService.checkFuelingBadges(user, vehicle);

        return mapToDTO(saved);
    }

    @Transactional
    public FuelingResponseDTO updateFueling(Integer fuelingId, FuelingDTO dto, String email) {

        User user = userRepository.findByEmailForUpdate(email);
        FuelEntry fuelEntry = getOwnedFueling(fuelingId, user);
        vehicleRepository.findByIdForUpdate(fuelEntry.getVehicle().getId());

        if (dto.getVehicleId() != null && !fuelEntry.getVehicle().getId().equals(dto.getVehicleId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Fueling cannot be reassigned to another vehicle");
        }

        validateFuelCompatibility(fuelEntry.getVehicle().getVehicleEnergyType(), dto.getFuelType());
        stationService.apply(fuelEntry, dto);

        fuelEntry.setDate(dto.getDate());
        fuelEntry.setOdometer(dto.getOdometer());
        fuelEntry.setRefueling(dto.getRefueling());
        fuelEntry.setFuelType(dto.getFuelType());
        fuelEntry.setDistance(dto.getDistance());
        fuelEntry.setLiters(dto.getLiters());
        fuelEntry.setPriceTotal(dto.getPriceTotal());

        fuelEntry.setPricePerLiter(unitPrice(dto));

        fuelEntry.setDrivingType(dto.getDrivingType());
        fuelEntry.setTireType(dto.getTireType());
        fuelEntry.setHighway(dto.getHighway() != null ? dto.getHighway() : false);
        fuelEntry.setCity(dto.getCity() != null ? dto.getCity() : false);
        fuelEntry.setRoad(dto.getRoad() != null ? dto.getRoad() : false);
        fuelEntry.setAc(dto.getAc() != null ? dto.getAc() : false);
        fuelEntry.setTrailer(dto.getTrailer() != null ? dto.getTrailer() : false);
        fuelEntry.setHeating(dto.getHeating() != null ? dto.getHeating() : false);
        fuelEntry.setBoardConsumption(dto.getBoardConsumption());
        fuelEntry.setAverageSpeed(dto.getAverageSpeed());
        fuelEntry.setDrivingMinutes(dto.getDrivingMinutes());
        fuelEntry.setNotes(dto.getNotes());

        FuelEntry saved = fuelingRepository.save(fuelEntry);

        updateVehicleAverages(saved.getVehicle());

        badgeService.checkFuelingBadges(user, fuelEntry.getVehicle());

        return mapToDTO(saved);
    }

    @Transactional
    public void deleteFueling(Integer fuelingId, String email) {

        User user = userRepository.findByEmailForUpdate(email);
        FuelEntry fuelEntry = getOwnedFueling(fuelingId, user);
        vehicleRepository.findByIdForUpdate(fuelEntry.getVehicle().getId());
        Vehicle vehicle = fuelEntry.getVehicle();

        fuelingRepository.delete(fuelEntry);
        fuelingRepository.flush();

        updateVehicleAverages(vehicle);
    }

    public List<FuelingResponseDTO> getVehicleFuelings(
            Integer vehicleId,
            String email) {

        User user = userRepository.findByEmail(email);

        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Vehicle not found"));

        if (!vehicle.getUser().getId().equals(user.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Forbidden");
        }

        return fuelingRepository.findByVehicleIdOrderByDateDesc(vehicleId)
                .stream()
                .map(this::mapToDTO)
                .toList();
    }

    private FuelEntry getOwnedFueling(Integer fuelingId, User user) {

        FuelEntry fuelEntry = fuelingRepository.findById(fuelingId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Fueling not found"));

        if (!fuelEntry.getVehicle().getUser().getId().equals(user.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Forbidden");
        }

        return fuelEntry;
    }

    private BigDecimal unitPrice(FuelingDTO dto) {
        BigDecimal price = dto.getPriceTotal().divide(dto.getLiters(), 3, RoundingMode.HALF_UP);
        if (price.precision() > 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El precio por unidad supera 99,999 €. Comprueba el importe y la cantidad.");
        }
        return price;
    }

    private void validateFuelCompatibility(VehicleEnergyType energyType, FuelType fuelType) {
        boolean compatible = switch (energyType) {
            case gasoline -> fuelType == FuelType.gasoline_95 || fuelType == FuelType.gasoline_98;
            case diesel -> fuelType == FuelType.diesel || fuelType == FuelType.diesel_premium
                    || fuelType == FuelType.biodiesel;
            case electric -> fuelType == FuelType.electricity;
            case hybrid_gasoline -> fuelType == FuelType.gasoline_95 || fuelType == FuelType.gasoline_98;
            case hybrid_diesel -> fuelType == FuelType.diesel || fuelType == FuelType.diesel_premium
                    || fuelType == FuelType.biodiesel;
            case plug_in_hybrid_gasoline -> fuelType == FuelType.gasoline_95 || fuelType == FuelType.gasoline_98
                    || fuelType == FuelType.electricity;
            case plug_in_hybrid_diesel -> fuelType == FuelType.diesel || fuelType == FuelType.diesel_premium
                    || fuelType == FuelType.biodiesel || fuelType == FuelType.electricity;
            case glp -> fuelType == FuelType.glp || fuelType == FuelType.gasoline_95
                    || fuelType == FuelType.gasoline_98;
            case gnc -> fuelType == FuelType.gnc || fuelType == FuelType.gasoline_95
                    || fuelType == FuelType.gasoline_98;
            case hydrogen -> fuelType == FuelType.hydrogen;
            case ethanol -> fuelType == FuelType.e85 || fuelType == FuelType.gasoline_95
                    || fuelType == FuelType.gasoline_98;
        };

        if (!compatible) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El combustible no es compatible con el tipo de energía del vehículo");
        }
    }

    private void updateVehicleAverages(Vehicle vehicle) {
        List<FuelEntry> fuelings = fuelingRepository.findByVehicleIdOrderByDateDesc(vehicle.getId());

        int count = fuelings.size();
        vehicle.setFuelEntriesCount(count);

        ConsumptionCalculator.ConsumptionSummary summary = consumptionCalculator.calculate(fuelings, vehicle);

        if (count < 5 || summary.verifiedCycles() == 0) {
            vehicle.setAvgConsumption(null);
        } else {
            vehicle.setAvgConsumption(summary.averageConsumption().doubleValue());
        }

        vehicleRepository.save(vehicle);
    }

    FuelingResponseDTO mapToDTO(FuelEntry fuelEntry) {

        FuelingResponseDTO dto = new FuelingResponseDTO();

        dto.setId(fuelEntry.getId());
        dto.setDate(fuelEntry.getDate());
        dto.setOdometer(fuelEntry.getOdometer());
        dto.setRefueling(fuelEntry.getRefueling());
        dto.setFuelType(fuelEntry.getFuelType());
        dto.setDistance(fuelEntry.getDistance());
        dto.setLiters(fuelEntry.getLiters());
        dto.setPriceTotal(fuelEntry.getPriceTotal());
        dto.setPricePerLiter(fuelEntry.getPricePerLiter());
        dto.setDrivingType(fuelEntry.getDrivingType());
        dto.setTireType(fuelEntry.getTireType());
        dto.setHighway(fuelEntry.getHighway());
        dto.setCity(fuelEntry.getCity());
        dto.setRoad(fuelEntry.getRoad());
        dto.setAc(fuelEntry.getAc());
        dto.setTrailer(fuelEntry.getTrailer());
        dto.setHeating(fuelEntry.getHeating());
        dto.setBoardConsumption(fuelEntry.getBoardConsumption());
        dto.setAverageSpeed(fuelEntry.getAverageSpeed());
        dto.setDrivingMinutes(fuelEntry.getDrivingMinutes());
        dto.setNotes(fuelEntry.getNotes());
        dto.setStation(fuelEntry.getStation());

        return dto;
    }
}
