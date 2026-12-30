package com.fuelytics.backend.dto;

import jakarta.validation.constraints.NotNull;

public class UserPrivacyDTO {

    @NotNull(message = "La visibilidad del perfil es obligatoria")
    private Boolean profilePublic;

    @jakarta.validation.Valid
    private java.util.List<@NotNull VehiclePrivacy> vehicles;

    public record VehiclePrivacy(@NotNull Integer id, @NotNull Boolean isPublic,
            @NotNull Boolean showFuelData, @NotNull Boolean showExpenses, @NotNull Boolean showStatistics,
            Boolean showStationBrand) {}

    public java.util.List<VehiclePrivacy> getVehicles() { return vehicles; }
    public void setVehicles(java.util.List<VehiclePrivacy> vehicles) { this.vehicles = vehicles; }

    public Boolean getProfilePublic() {
        return profilePublic;
    }

    public void setProfilePublic(Boolean profilePublic) {
        this.profilePublic = profilePublic;
    }
}
