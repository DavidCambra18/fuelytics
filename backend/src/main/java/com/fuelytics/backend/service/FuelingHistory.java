package com.fuelytics.backend.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import com.fuelytics.backend.entity.FuelEntry;
import com.fuelytics.backend.entity.enums.*;
import com.fuelytics.backend.service.ConsumptionCalculator.Measurement;

final class FuelingHistory {
    record Value(String state, BigDecimal consumption, BigDecimal distance, BigDecimal quantity,
                 BigDecimal price, Long minutes) {
        Value(String state, BigDecimal consumption) { this(state, consumption, null, null, null, null); }
    }

    record Reading(FuelEntry entry, Value cycle) {}

    static Set<FuelType> fuels(FuelType type) {
        var group = EnumSet.allOf(FuelType.class);
        group.removeIf(candidate -> ConsumptionCalculator.measurementFor(candidate) != ConsumptionCalculator.measurementFor(type));
        return group;
    }

    static Map<Integer, Value> values(List<FuelEntry> entries, VehicleType vehicleType) {
        var result = new HashMap<Integer, Value>();
        for (var reading : readings(entries, vehicleType)) result.put(reading.entry().getId(), reading.cycle());
        return result;
    }

    static List<Reading> readings(List<FuelEntry> entries, VehicleType vehicleType) {
        var states = new EnumMap<Measurement, Cycle>(Measurement.class);
        var factor = BigDecimal.valueOf(vehicleType == VehicleType.agricultural ? 1 : 100);
        return entries.stream().sorted(Comparator
                .comparing(FuelEntry::getDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(FuelEntry::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(entry -> {
                    var source = ConsumptionCalculator.measurementFor(entry.getFuelType());
                    var state = states.get(source);
                    if (entry.getRefueling() == RefuelingType.initial) {
                        states.put(source, new Cycle());
                        return new Reading(entry, new Value("start", null));
                    }
                    boolean full = entry.getRefueling() == RefuelingType.complete;
                    // Every full tank starts a fresh cycle, even if the previous one had no distance.
                    if (full) states.put(source, new Cycle());
                    if (state == null) return new Reading(entry, new Value(full ? "start" : "partial", null));
                    return new Reading(entry, state.accept(entry, full, factor));
                }).toList();
    }

    private static final class Cycle {
        private BigDecimal distance = BigDecimal.ZERO;
        private BigDecimal quantity = BigDecimal.ZERO;
        private BigDecimal price = BigDecimal.ZERO;
        private long minutes;
        private boolean timed = true;

        Value accept(FuelEntry entry, boolean full, BigDecimal factor) {
            distance = distance.add(Objects.requireNonNullElse(entry.getDistance(), BigDecimal.ZERO));
            quantity = quantity.add(Objects.requireNonNullElse(entry.getLiters(), BigDecimal.ZERO));
            price = price.add(Objects.requireNonNullElse(entry.getPriceTotal(), BigDecimal.ZERO));
            if (entry.getDrivingMinutes() == null || entry.getDrivingMinutes() <= 0) timed = false;
            else minutes += entry.getDrivingMinutes();
            var rate = distance.signum() > 0 ? quantity.multiply(factor).divide(distance, 12, RoundingMode.HALF_UP) : null;
            if (!full) return new Value("estimated", rate);
            if (rate == null) return new Value("start", null);
            return new Value("verified", rate, distance, quantity, price, timed ? minutes : null);
        }
    }
}
