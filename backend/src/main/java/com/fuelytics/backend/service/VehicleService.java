package com.fuelytics.backend.service;

import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

import com.fuelytics.backend.dto.ExpensePublicDTO;
import com.fuelytics.backend.dto.FuelEntryPublicDTO;
import com.fuelytics.backend.dto.VehicleDTO;
import com.fuelytics.backend.dto.VehicleResponseDTO;
import com.fuelytics.backend.dto.VehicleUpdateDTO;
import com.fuelytics.backend.entity.User;
import com.fuelytics.backend.entity.Vehicle;
import com.fuelytics.backend.repository.UserRepository;
import com.fuelytics.backend.repository.VehicleRepository;
import com.fuelytics.backend.repository.FuelingRepository;
import com.fuelytics.backend.repository.ExpenseRepository;

import com.fuelytics.backend.dto.AlertResponseDTO;
import com.fuelytics.backend.entity.FuelEntry;
import com.fuelytics.backend.entity.Expense;
import com.fuelytics.backend.entity.enums.VehicleType;
import com.fuelytics.backend.entity.enums.VehicleEnergyType;
import com.fuelytics.backend.entity.enums.ExpenseType;

@Service
public class VehicleService {

    private final VehicleRepository vehicleRepository;
    private final UserRepository userRepository;
    private final FuelingRepository fuelingRepository;
    private final ExpenseRepository expenseRepository;
    private final ConsumptionCalculator consumptionCalculator;

    public VehicleService(VehicleRepository vehicleRepository,
            UserRepository userRepository,
            FuelingRepository fuelingRepository,
            ExpenseRepository expenseRepository,
            ConsumptionCalculator consumptionCalculator) {
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
        this.fuelingRepository = fuelingRepository;
        this.expenseRepository = expenseRepository;
        this.consumptionCalculator = consumptionCalculator;
    }

    public VehicleResponseDTO createVehicle(VehicleDTO dto, String email) {

        User user = userRepository.findByEmail(email);

        Vehicle v = new Vehicle();

        v.setUser(user);
        v.setVehicleType(dto.getVehicleType());
        v.setVehicleEnergyType(dto.getVehicleEnergyType());
        v.setBrand(dto.getBrand());
        v.setModel(dto.getModel());
        v.setPower(dto.getPower());
        v.setCc(v.getVehicleEnergyType() == VehicleEnergyType.electric ? null : dto.getCc());
        v.setYear(dto.getYear());
        v.setOdometer(dto.getOdometer());
        v.setTankCapacity(dto.getTankCapacity());
        v.setOfficialConsumption(dto.getOfficialConsumption());
        v.setGearbox(dto.getGearbox());

        v.setIsPublic(false);
        v.setShowFuelData(true);
        v.setShowExpenses(false);
        v.setShowStatistics(true);

        Vehicle saved = vehicleRepository.save(v);

        return mapToDTO(saved);
    }

    public List<VehicleResponseDTO> getVehicles(String email) {

        User user = userRepository.findByEmail(email);

        Map<Integer, Integer> odometers = fuelingRepository.maxOdometersForUser(user.getId()).stream()
                .filter(value -> value.getOdometer() != null)
                .collect(java.util.stream.Collectors.toMap(FuelingRepository.VehicleOdometer::getVehicleId,
                        FuelingRepository.VehicleOdometer::getOdometer));
        return vehicleRepository.findByUserId(user.getId()).stream()
                .map(vehicle -> mapToDTO(vehicle, Math.max(vehicle.getOdometer() == null ? 0 : vehicle.getOdometer(),
                        odometers.getOrDefault(vehicle.getId(), 0))))
                .toList();
    }

    private VehicleResponseDTO mapToDTO(Vehicle v) {
        return mapToDTO(v, currentOdometer(v));
    }

    private VehicleResponseDTO mapToDTO(Vehicle v, int odometer) {
        VehicleResponseDTO dto = new VehicleResponseDTO();

        dto.setId(v.getId());
        dto.setVehicleType(v.getVehicleType());
        dto.setVehicleEnergyType(v.getVehicleEnergyType());
        dto.setBrand(v.getBrand());
        dto.setModel(v.getModel());
        dto.setPower(v.getPower());
        dto.setCc(v.getVehicleEnergyType() == VehicleEnergyType.electric ? null : v.getCc());
        dto.setYear(v.getYear());
        dto.setOdometer(odometer);
        dto.setTankCapacity(v.getTankCapacity());
        dto.setGearbox(v.getGearbox());
        dto.setOfficialConsumption(v.getOfficialConsumption());
        dto.setAvgConsumption(v.getAvgConsumption());
        dto.setFuelEntriesCount(v.getFuelEntriesCount());
        dto.setIsPublic(v.getIsPublic());
        dto.setShowFuelData(v.getShowFuelData());
        dto.setShowStationBrand(v.getShowStationBrand());
        dto.setShowExpenses(v.getShowExpenses());
        dto.setShowStatistics(v.getShowStatistics());

        return dto;
    }

    public VehicleResponseDTO getVehicleById(Integer id, String email) {

        Vehicle v = vehicleRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Vehiculo no encontrado"));

        boolean isOwner = email != null && email.equals(v.getUser().getEmail());

        if (!Boolean.TRUE.equals(v.getIsPublic()) && !isOwner) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Este vehiculo es privado");
        }

        VehicleResponseDTO response = mapToDTO(v);
        if (!isOwner) {
            if (!Boolean.TRUE.equals(v.getShowStatistics())) {
                response.setAvgConsumption(null);
            }
            if (!Boolean.TRUE.equals(v.getShowFuelData()) && !Boolean.TRUE.equals(v.getShowStatistics())) {
                response.setFuelEntriesCount(null);
            }
        }
        return response;
    }

    @Transactional
    public VehicleResponseDTO updateVehicle(
            Integer id,
            VehicleUpdateDTO dto,
            String email) {

        User user = userRepository.findByEmailForUpdate(email);

        Vehicle vehicle = vehicleRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Vehicle not found"));

        if (!vehicle.getUser().getId().equals(user.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Forbidden");
        }

        boolean hasFuelings = fuelingRepository.existsByVehicleId(id);
        if (hasFuelings && dto.getVehicleEnergyType() != null
                && dto.getVehicleEnergyType() != vehicle.getVehicleEnergyType()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede cambiar la energía de un vehículo con repostajes registrados");
        }
        if (hasFuelings && dto.getVehicleType() != null
                && (dto.getVehicleType() == VehicleType.agricultural)
                        != (vehicle.getVehicleType() == VehicleType.agricultural)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede cambiar entre kilómetros y horas con repostajes registrados");
        }

        if (dto.getBrand() != null) {
            vehicle.setBrand(dto.getBrand());
        }

        if (dto.getVehicleType() != null) {
            vehicle.setVehicleType(dto.getVehicleType());
        }

        if (dto.getVehicleEnergyType() != null) {
            vehicle.setVehicleEnergyType(dto.getVehicleEnergyType());
        }

        if (dto.getModel() != null) {
            vehicle.setModel(dto.getModel());
        }

        if (dto.getPower() != null) {
            vehicle.setPower(dto.getPower());
        }

        if (vehicle.getVehicleEnergyType() == VehicleEnergyType.electric) {
            vehicle.setCc(null);
        } else if (dto.hasCc()) {
            vehicle.setCc(dto.getCc());
        }

        if (dto.getYear() != null) {
            vehicle.setYear(dto.getYear());
        }

        if (dto.hasOdometer()) {
            vehicle.setOdometer(dto.getOdometer());
        }

        if (dto.getTankCapacity() != null) {
            vehicle.setTankCapacity(dto.getTankCapacity());
        }

        if (dto.getGearbox() != null) {
            vehicle.setGearbox(dto.getGearbox());
        }

        if (dto.hasOfficialConsumption()) {
            vehicle.setOfficialConsumption(dto.getOfficialConsumption());
        }

        if (dto.getIsPublic() != null) {
            vehicle.setIsPublic(dto.getIsPublic());

            if (!dto.getIsPublic()) {
                vehicle.setShowFuelData(false);
                vehicle.setShowExpenses(false);
                vehicle.setShowStatistics(false);
            }
        }

        if (Boolean.TRUE.equals(vehicle.getIsPublic())) {
            if (dto.getShowFuelData() != null) {
                vehicle.setShowFuelData(dto.getShowFuelData());
            }

            if (dto.getShowExpenses() != null) {
                vehicle.setShowExpenses(dto.getShowExpenses());
            }

            if (dto.getShowStatistics() != null) {
                vehicle.setShowStatistics(dto.getShowStatistics());
            }
        }

        if (!Boolean.TRUE.equals(vehicle.getIsPublic()) || !Boolean.TRUE.equals(vehicle.getShowFuelData())) {
            vehicle.setShowStationBrand(false);
        } else if (dto.getShowStationBrand() != null) {
            vehicle.setShowStationBrand(dto.getShowStationBrand());
        }

        Vehicle savedVehicle = vehicleRepository.save(vehicle);

        return mapToDTO(savedVehicle);
    }

    public void deleteVehicle(Integer id, String email) {

        User user = userRepository.findByEmail(email);

        Vehicle vehicle = vehicleRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Vehicle not found"));

        if (!vehicle.getUser().getId().equals(user.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Forbidden");
        }

        vehicleRepository.delete(vehicle);
    }

    public List<FuelEntryPublicDTO> getVehicleFuelings(Integer vehicleId, String email) {
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehículo no encontrado"));

        boolean isOwner = email != null && vehicle.getUser().getEmail().equals(email);

        if (!isOwner
                && (!Boolean.TRUE.equals(vehicle.getIsPublic()) || !Boolean.TRUE.equals(vehicle.getShowFuelData()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Los repostajes de este vehículo son privados");
        }

        return fuelingRepository.findByVehicleIdOrderByDateDesc(vehicleId).stream().map(fuel -> {
            FuelEntryPublicDTO dto = new FuelEntryPublicDTO();
            dto.setId(fuel.getId());
            dto.setDate(fuel.getDate());
            dto.setLiters(fuel.getLiters());
            dto.setPriceTotal(fuel.getPriceTotal());
            dto.setDistance(fuel.getDistance());
            dto.setBoardConsumption(fuel.getBoardConsumption());
            dto.setFuelType(fuel.getFuelType());
            if (Boolean.TRUE.equals(vehicle.getIsPublic()) && Boolean.TRUE.equals(vehicle.getShowFuelData())
                    && Boolean.TRUE.equals(vehicle.getShowStationBrand()) && fuel.getStation() != null) {
                dto.setStationBrand(fuel.getStation().brand());
            }
            return dto;
        }).toList();
    }

    public List<ExpensePublicDTO> getVehicleExpenses(Integer vehicleId, String email) {
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehículo no encontrado"));

        boolean isOwner = email != null && vehicle.getUser().getEmail().equals(email);

        if (!isOwner
                && (!Boolean.TRUE.equals(vehicle.getIsPublic()) || !Boolean.TRUE.equals(vehicle.getShowExpenses()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Los gastos de este vehículo son privados");
        }

        return expenseRepository.findByVehicleIdOrderByDateDesc(vehicleId).stream().map(expense -> {
            ExpensePublicDTO dto = new ExpensePublicDTO();
            dto.setId(expense.getId());
            dto.setDate(expense.getDate());
            dto.setType(expense.getType() != null ? expense.getType().name() : null);
            dto.setCost(expense.getCost());
            return dto;
        }).toList();
    }

    public Map<String, Object> getVehicleStatistics(Integer vehicleId, String email) {
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehículo no encontrado"));

        boolean isOwner = email != null && vehicle.getUser().getEmail().equals(email);

        if (!isOwner
                && (!Boolean.TRUE.equals(vehicle.getIsPublic()) || !Boolean.TRUE.equals(vehicle.getShowStatistics()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Las estadísticas de este vehículo son privadas");
        }

        List<FuelEntry> fuelings = fuelingRepository.findByVehicleIdOrderByDateDesc(vehicleId);
        ConsumptionCalculator.ConsumptionSummary summary = consumptionCalculator.calculate(fuelings, vehicle);
        Map<String, Object> statistics = new LinkedHashMap<>();
        statistics.put("vehicleId", vehicleId);
        statistics.put("entryCount", fuelings.size());
        statistics.put("verifiedCycles", summary.verifiedCycles());
        statistics.put("averageConsumption",
                summary.verifiedCycles() > 0 ? summary.averageConsumption() : null);
        statistics.put("verifiedDistance", summary.verifiedDistance());
        statistics.put("verifiedQuantity", summary.verifiedQuantity());
        statistics.put("averageUnitPrice",
                summary.verifiedCycles() > 0 ? summary.averageUnitPrice() : null);
        statistics.put("measurement", summary.measurement().name().toLowerCase());
        return statistics;
    }

    public List<AlertResponseDTO> getVehicleAlerts(Integer vehicleId, String email) {
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehículo no encontrado"));

        boolean isOwner = email != null && vehicle.getUser().getEmail().equals(email);
        if (!isOwner) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acceso denegado");
        }

        final Integer currentOdometer = currentOdometer(vehicle);

        List<Expense> expenses = expenseRepository.findByVehicleIdOrderByDateDesc(vehicleId);

        return expenses.stream()
                .filter(e -> e.getType() == ExpenseType.maintenance)
                .filter(e -> (e.getNextMaintenanceKm() != null && e.getNextMaintenanceKm() > 0)
                        || e.getNextMaintenanceDate() != null)
                .map(e -> {
                    AlertResponseDTO dto = new AlertResponseDTO();
                    dto.setExpenseId(e.getId());
                    dto.setExpenseType(e.getType() != null ? e.getType().name() : "maintenance");
                    dto.setDescription(e.getDescription());
                    dto.setNextMaintenanceDate(e.getNextMaintenanceDate());

                    Integer difference = e.getNextMaintenanceKm() != null && e.getNextMaintenanceKm() > 0
                            ? e.getNextMaintenanceKm() - currentOdometer
                            : null;
                    Long remainingDays = e.getNextMaintenanceDate() != null
                            ? ChronoUnit.DAYS.between(LocalDate.now(), e.getNextMaintenanceDate())
                            : null;
                    dto.setRemainingKm(difference);
                    dto.setRemainingDays(remainingDays);

                    if ((difference != null && difference <= 500)
                            || (remainingDays != null && remainingDays <= 7)) {
                        dto.setUrgency("CRITICAL");
                    } else if ((difference != null && difference <= 1200)
                            || (remainingDays != null && remainingDays <= 30)) {
                        dto.setUrgency("WARNING");
                    } else {
                        dto.setUrgency("OK");
                    }

                    return dto;
                }).toList();
    }

    @Transactional
    public void completeAlert(Integer vehicleId, Integer expenseId, String email) {
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehículo no encontrado"));
        if (!vehicle.getUser().getEmail().equals(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acceso denegado");
        }

        Expense expense = expenseRepository.findById(expenseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Gasto no encontrado"));
        if (!expense.getVehicle().getId().equals(vehicleId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La alerta no pertenece al vehículo");
        }

        expense.setNextMaintenanceKm(null);
        expense.setNextMaintenanceDate(null);
        expenseRepository.save(expense);
    }

    private int currentOdometer(Vehicle vehicle) {
        Integer historyOdometer = fuelingRepository.findMaxOdometerByVehicleId(vehicle.getId());
        return Math.max(vehicle.getOdometer() != null ? vehicle.getOdometer() : 0,
                historyOdometer != null ? historyOdometer : 0);
    }
}
