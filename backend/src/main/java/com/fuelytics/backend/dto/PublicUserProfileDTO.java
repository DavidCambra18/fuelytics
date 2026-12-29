package com.fuelytics.backend.dto;

import java.util.List;

public record PublicUserProfileDTO(String username, List<VehicleSummary> vehicles) {
    public record VehicleSummary(Integer id, String brand, String model, Integer year, boolean isPublic) {}
}
