package com.fuelytics.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import com.fuelytics.backend.entity.*;
import com.fuelytics.backend.entity.enums.*;
import com.fuelytics.backend.repository.*;

class ExportUnicodeTest {
    @Test
    void electricReportsUseChargeLabelsAndElectricityUnits() throws Exception {
        var vehicles = mock(VehicleRepository.class);
        var users = mock(UserRepository.class);
        var fuelings = mock(FuelingRepository.class);
        var expenses = mock(ExpenseRepository.class);
        var owner = new User();
        owner.setId(1);
        var vehicle = new Vehicle();
        vehicle.setId(2);
        vehicle.setUser(owner);
        vehicle.setBrand("Hyundai");
        vehicle.setModel("Kona Electric");
        vehicle.setVehicleEnergyType(VehicleEnergyType.electric);
        vehicle.setVehicleType(VehicleType.car);
        var charge = new FuelEntry();
        charge.setDate(LocalDate.of(2026, 12, 11));
        charge.setFuelType(FuelType.electricity);
        charge.setRefueling(RefuelingType.partial);
        charge.setDistance(new BigDecimal("100"));
        charge.setLiters(new BigDecimal("12"));
        charge.setPriceTotal(new BigDecimal("3"));
        charge.setPricePerLiter(new BigDecimal("0.250"));
        charge.setDrivingMinutes(755);
        when(users.findByEmail("owner@example.com")).thenReturn(owner);
        when(vehicles.findById(2)).thenReturn(Optional.of(vehicle));
        when(fuelings.findByVehicleIdOrderByDateDesc(2)).thenReturn(List.of(charge));
        var service = new ExportService(vehicles, users, fuelings, expenses, new ConsumptionCalculator());

        var history = service.exportFuelings(2, null, null, "owner@example.com");
        assertTrue(history.getHeaders().getFirst("Content-Disposition").contains("fuelytics_recargas"));
        try (var document = Loader.loadPDF(history.getBody())) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("Informe de recargas"));
            assertTrue(text.contains("Parcial"));
            assertTrue(text.contains("12 kWh"));
            assertTrue(text.contains("TRIP"), text);
            assertTrue(text.contains("12 h 35 min"), text);
            assertTrue(text.contains("€/kWh"));
        }
        try (var document = Loader.loadPDF(service.exportSummary(2, null, null, "owner@example.com").getBody())) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("Recargas"));
            assertTrue(text.contains("Coste electricidad"));
            assertTrue(text.contains("kWh/100 km"));
            assertTrue(text.contains("€/kWh"));
        }
    }

    @Test
    void exportsUnicodeNamesAndReplacesUnsupportedGlyphsWithoutFailing() throws Exception {
        var vehicles = mock(VehicleRepository.class);
        var users = mock(UserRepository.class);
        var expenses = mock(ExpenseRepository.class);
        User owner = new User();
        owner.setId(1);
        Vehicle vehicle = new Vehicle();
        vehicle.setId(2);
        vehicle.setUser(owner);
        vehicle.setBrand("Škoda");
        vehicle.setModel("Αθήνα 🚗");
        vehicle.setVehicleEnergyType(VehicleEnergyType.gasoline);
        vehicle.setVehicleType(VehicleType.car);
        Expense expense = new Expense();
        expense.setDate(LocalDate.of(2026, 10, 21));
        expense.setCost(BigDecimal.TEN);
        expense.setDescription("Revisión Ж 🚗 漢字");
        when(users.findByEmail("owner@example.com")).thenReturn(owner);
        when(vehicles.findById(2)).thenReturn(Optional.of(vehicle));
        when(expenses.findByVehicleIdOrderByDateDesc(2)).thenReturn(List.of(expense));
        var service = new ExportService(vehicles, users, mock(FuelingRepository.class), expenses, new ConsumptionCalculator());
        byte[] body = service.exportExpenses(2, null, null, "owner@example.com").getBody();
        assertNotNull(body);
        try (var document = Loader.loadPDF(body)) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("Škoda"));
            assertTrue(text.contains("Αθήνα"));
            assertTrue(text.contains("Revisión Ж"));
            assertTrue(text.contains("?"));
        }
    }
}
