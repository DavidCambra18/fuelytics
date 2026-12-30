package com.fuelytics.backend.entity;

import java.util.Map;

/** One Ministry station, independent of the fuel selected on the map. */
public record GasStation(
        String externalId,
        String name,
        String address,
        String postalCode,
        String locality,
        String municipality,
        String municipalityId,
        String province,
        String provinceId,
        String regionId,
        Double latitude,
        Double longitude,
        String schedule,
        String margin,
        String saleType,
        Map<String, Double> prices) {

    public GasStation {
        if (externalId == null || externalId.isBlank()) {
            throw new IllegalArgumentException("La estación no tiene IDEESS");
        }
        prices = Map.copyOf(prices);
    }

    public boolean hasCoordinates() {
        return latitude != null && longitude != null;
    }

    public Double priceFor(String fuelType) {
        return switch (fuelType) {
            case "dieselPremium" -> prices.get("Gasoleo Premium");
            case "gasoline95" -> preferredPrice("Gasolina 95 E5", "Gasolina 95 E10", "Gasolina 95 E25");
            case "gasoline98" -> preferredPrice("Gasolina 98 E5", "Gasolina 98 E10");
            case "glp" -> prices.get("Gases licuados del petróleo");
            case "gnc" -> prices.get("Gas Natural Comprimido");
            case "gnl" -> prices.get("Gas Natural Licuado");
            case "biodiesel" -> prices.get("Biodiesel");
            case "bioethanol" -> prices.get("Bioetanol");
            default -> prices.get("Gasoleo A");
        };
    }

    private Double preferredPrice(String... products) {
        for (String product : products) {
            Double price = prices.get(product);
            if (price != null) {
                return price;
            }
        }
        return null;
    }
}
