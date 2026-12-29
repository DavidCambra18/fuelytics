package com.fuelytics.backend.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.springframework.stereotype.Component;

import com.fuelytics.backend.entity.FuelEntry;
import com.fuelytics.backend.entity.Vehicle;
import com.fuelytics.backend.entity.enums.FuelType;
import com.fuelytics.backend.entity.enums.VehicleEnergyType;
import com.fuelytics.backend.entity.enums.VehicleType;

@Component
public class ConsumptionCalculator {

    public ConsumptionSummary calculate(List<FuelEntry> entries, Vehicle vehicle) {
        return calculate(entries, vehicle, null, null);
    }

    // Attribute a closed cycle to its closing date, retaining its earlier baseline and partial fills.
    public ConsumptionSummary calculate(List<FuelEntry> entries, Vehicle vehicle,
            java.time.LocalDate startDate, java.time.LocalDate endDate) {
        Measurement measurement = measurementFor(vehicle.getVehicleEnergyType());
        BigDecimal verifiedDistance = BigDecimal.ZERO;
        BigDecimal verifiedQuantity = BigDecimal.ZERO;
        BigDecimal verifiedCost = BigDecimal.ZERO;
        int verifiedCycles = 0;
        for (var reading : FuelingHistory.readings(entries, vehicle.getVehicleType())) {
            var date = reading.entry().getDate();
            var cycle = reading.cycle();
            if (measurementFor(reading.entry().getFuelType()) != measurement || !"verified".equals(cycle.state())
                    || date == null || (startDate != null && date.isBefore(startDate))
                    || (endDate != null && date.isAfter(endDate))) continue;
            verifiedDistance = verifiedDistance.add(cycle.distance());
            verifiedQuantity = verifiedQuantity.add(cycle.quantity());
            verifiedCost = verifiedCost.add(cycle.price());
            verifiedCycles++;
        }

        int factor = vehicle.getVehicleType() == VehicleType.agricultural ? 1 : 100;
        BigDecimal averageConsumption = divide(verifiedQuantity.multiply(BigDecimal.valueOf(factor)), verifiedDistance, 2);
        BigDecimal costPerUnit = divide(verifiedCost.multiply(BigDecimal.valueOf(factor)), verifiedDistance, 2);
        BigDecimal averageUnitPrice = divide(verifiedCost, verifiedQuantity, 3);

        return new ConsumptionSummary(
                measurement,
                verifiedCycles,
                verifiedDistance,
                verifiedQuantity,
                verifiedCost,
                averageConsumption,
                costPerUnit,
                averageUnitPrice);
    }

    static Measurement measurementFor(VehicleEnergyType energyType) {
        if (energyType == VehicleEnergyType.glp) return Measurement.LPG;
        if (energyType == VehicleEnergyType.ethanol) return Measurement.ETHANOL;
        if (energyType == VehicleEnergyType.electric) {
            return Measurement.ELECTRICITY;
        }
        if (energyType == VehicleEnergyType.hydrogen) {
            return Measurement.HYDROGEN;
        }
        if (energyType == VehicleEnergyType.gnc) {
            return Measurement.GAS_MASS;
        }
        return Measurement.LIQUID;
    }

    static Measurement measurementFor(FuelType fuelType) {
        if (fuelType == FuelType.glp) return Measurement.LPG;
        if (fuelType == FuelType.e85) return Measurement.ETHANOL;
        if (fuelType == FuelType.electricity) {
            return Measurement.ELECTRICITY;
        }
        if (fuelType == FuelType.hydrogen) {
            return Measurement.HYDROGEN;
        }
        if (fuelType == FuelType.gnc) {
            return Measurement.GAS_MASS;
        }
        return Measurement.LIQUID;
    }

    private BigDecimal divide(BigDecimal numerator, BigDecimal denominator, int scale) {
        if (denominator.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return numerator.divide(denominator, scale, RoundingMode.HALF_UP);
    }

    public enum Measurement {
        LPG,
        ETHANOL,
        LIQUID,
        ELECTRICITY,
        HYDROGEN,
        GAS_MASS
    }

    public record ConsumptionSummary(
            Measurement measurement,
            int verifiedCycles,
            BigDecimal verifiedDistance,
            BigDecimal verifiedQuantity,
            BigDecimal verifiedCost,
            BigDecimal averageConsumption,
            BigDecimal costPerUnit,
            BigDecimal averageUnitPrice) {
    }
}
