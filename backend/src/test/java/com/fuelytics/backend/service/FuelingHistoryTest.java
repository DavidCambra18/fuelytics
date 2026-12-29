package com.fuelytics.backend.service;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;
import com.fuelytics.backend.entity.enums.*;
class FuelingHistoryTest {
    @Test void pageContextPreservesPartialCyclesAndSameDayOrder() {
        var first = ReleaseCorrectionsTest.entry(1,"2026-01-01",RefuelingType.initial,"0","40","60");
        var partial = ReleaseCorrectionsTest.entry(2,"2026-01-01",RefuelingType.partial,"200","20","30");
        var complete = ReleaseCorrectionsTest.entry(3,"2026-01-01",RefuelingType.complete,"300","25","40");
        var rows = FuelingHistory.values(List.of(first,partial,complete),VehicleType.car);
        assertEquals("start",rows.get(1).state()); assertNull(rows.get(1).consumption());
        assertEquals("estimated",rows.get(2).state()); assertEquals("verified",rows.get(3).state());
        assertEquals(0, new BigDecimal("9").compareTo(rows.get(3).consumption()));
        assertEquals(0,new BigDecimal("0.09").compareTo(FuelingHistory.values(List.of(first,partial,complete),VehicleType.agricultural).get(3).consumption()));
    }
    @Test void mixedSourcesHaveIndependentClocksAndZeroDistanceResets() {
        var base = ReleaseCorrectionsTest.entry(1,"2026-01-01",RefuelingType.initial,"0","40","60");
        var reset = ReleaseCorrectionsTest.entry(2,"2026-01-01",RefuelingType.complete,"0","10","15");
        var partial = ReleaseCorrectionsTest.entry(3,"2026-01-01",RefuelingType.partial,"50","5","8");
        var charge = ReleaseCorrectionsTest.entry(4,"2026-01-01",RefuelingType.complete,"80","14","5");
        var full = ReleaseCorrectionsTest.entry(5,"2026-01-01",RefuelingType.complete,"100","10","15");
        charge.setFuelType(FuelType.electricity);
        charge.setDrivingMinutes(90);
        full.setDrivingMinutes(100);
        var entries = List.of(full, base, partial, charge, reset);
        assertNull(FuelingHistory.values(entries, VehicleType.car).get(5).minutes());
        partial.setDrivingMinutes(60);
        var rows = FuelingHistory.values(entries, VehicleType.car);
        assertEquals("start", rows.get(2).state());
        assertEquals("start", rows.get(4).state());
        assertEquals(160L, rows.get(5).minutes());
        assertEquals(0, new BigDecimal("10").compareTo(rows.get(5).consumption()));
        assertFalse(FuelingHistory.fuels(FuelType.glp).contains(FuelType.gasoline_95));
    }

    @Test void measurementsNeverMixElectricityHydrogenGasAndLiquidFuel() {
        assertFalse(FuelingHistory.fuels(FuelType.diesel).contains(FuelType.electricity));
        assertFalse(FuelingHistory.fuels(FuelType.diesel).contains(FuelType.gnc));
        assertTrue(FuelingHistory.fuels(FuelType.diesel).contains(FuelType.gasoline_95));
        assertEquals(java.util.Set.of(FuelType.electricity),FuelingHistory.fuels(FuelType.electricity));
    }
}
