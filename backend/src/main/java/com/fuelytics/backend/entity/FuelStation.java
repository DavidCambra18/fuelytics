package com.fuelytics.backend.entity;

import java.util.List;
import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Private snapshot at the time of selection. Manual entries have no catalog ID. */
@Embeddable
public record FuelStation(
        @Column(name = "gas_station_id") Long id,
        @Column(name = "station_name", columnDefinition = "TEXT") String name,
        @Column(name = "station_address", columnDefinition = "TEXT") String address,
        @Column(name = "station_municipality", columnDefinition = "TEXT") String municipality,
        @Column(name = "station_brand", length = 60) String brand) {

    // Never use a location-bearing Ministry label or user-entered name as a public brand.
    public static final List<String> BRANDS = List.of(
            "Agla", "Agropal", "Alcampo", "Autonetoil", "Avia", "Ballenoil", "Beroil", "bonÀrea",
            "BP", "Campsa", "Carrefour", "Cepsa", "Disa", "EasyGas", "Eni", "Eroski", "EsclatOil",
            "Galp", "GasExpress", "GM Oil", "HAM", "Iberdoex", "IDS", "Meroil", "Moeve", "Molgas",
            "Naturgy", "Nieves", "Pcan", "Petrocat", "Petromiralles", "Petronor", "Petroprix",
            "Plenergy", "Plenoil", "Q8", "Repsol", "Shell", "Tamoil", "TotalEnergies", "Valcarce");
    public static final List<String> CHARGING_BRANDS = List.of(
            "Electra", "Endesa X", "Fastned", "Iberdrola", "IONITY", "Moeve", "Repsol", "Tesla", "Zunder");

    public static FuelStation fromCatalog(Long id, String label, String address, String municipality) {
        String name = label.strip();
        String normalized = name.toUpperCase(Locale.ROOT);
        String brand = switch (normalized) {
            case "BONAREA" -> "bonÀrea";
            case "GMOIL" -> "GM Oil";
            default -> BRANDS.stream().filter(b -> b.equalsIgnoreCase(name)).findFirst().orElse(null);
        };
        return new FuelStation(id, name.isEmpty() ? "Gasolinera" : name, address, municipality, brand);
    }
}
