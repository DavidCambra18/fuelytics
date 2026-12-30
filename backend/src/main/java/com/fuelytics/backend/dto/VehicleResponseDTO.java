package com.fuelytics.backend.dto;

import java.math.BigDecimal;

import com.fuelytics.backend.entity.enums.GearboxType;
import com.fuelytics.backend.entity.enums.VehicleEnergyType;
import com.fuelytics.backend.entity.enums.VehicleType;

public class VehicleResponseDTO {

    private Integer id;
    private VehicleType vehicleType;
    private VehicleEnergyType vehicleEnergyType;
    private String brand;
    private String model;
    private int power;
    private Integer cc;
    private int year;
    private Integer odometer;
    private BigDecimal tankCapacity;
    private GearboxType gearbox;
    private BigDecimal officialConsumption;
    private Double avgConsumption;
    private Integer fuelEntriesCount;
    private Boolean isPublic;
    private Boolean showFuelData;
    private Boolean showStationBrand;
    private Boolean showExpenses;
    private Boolean showStatistics;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public VehicleType getVehicleType() {
        return vehicleType;
    }

    public void setVehicleType(VehicleType vehicleType) {
        this.vehicleType = vehicleType;
    }

    public VehicleEnergyType getVehicleEnergyType() {
        return vehicleEnergyType;
    }

    public void setVehicleEnergyType(VehicleEnergyType vehicleEnergyType) {
        this.vehicleEnergyType = vehicleEnergyType;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public int getPower() {
        return power;
    }

    public void setPower(int power) {
        this.power = power;
    }

    public Integer getCc() {
        return cc;
    }

    public void setCc(Integer cc) {
        this.cc = cc;
    }

    public int getYear() {
        return year;
    }

    public void setYear(int year) {
        this.year = year;
    }

    public Integer getOdometer() {
        return odometer;
    }

    public void setOdometer(Integer odometer) {
        this.odometer = odometer;
    }

    public BigDecimal getTankCapacity() {
        return tankCapacity;
    }

    public void setTankCapacity(BigDecimal tankCapacity) {
        this.tankCapacity = tankCapacity;
    }

    public GearboxType getGearbox() {
        return gearbox;
    }

    public void setGearbox(GearboxType gearbox) {
        this.gearbox = gearbox;
    }

    public BigDecimal getOfficialConsumption() {
        return officialConsumption;
    }

    public void setOfficialConsumption(BigDecimal officialConsumption) {
        this.officialConsumption = officialConsumption;
    }

    public Double getAvgConsumption() {
        return avgConsumption;
    }

    public void setAvgConsumption(Double avgConsumption) {
        this.avgConsumption = avgConsumption;
    }

    public Integer getFuelEntriesCount() {
        return fuelEntriesCount;
    }

    public void setFuelEntriesCount(Integer fuelEntriesCount) {
        this.fuelEntriesCount = fuelEntriesCount;
    }

    public Boolean getIsPublic() {
        return isPublic;
    }

    public void setIsPublic(Boolean isPublic) {
        this.isPublic = isPublic;
    }

    public Boolean getShowStationBrand() { return showStationBrand; }
    public void setShowStationBrand(Boolean showStationBrand) { this.showStationBrand = showStationBrand; }

    public Boolean getShowFuelData() {
        return showFuelData;
    }

    public void setShowFuelData(Boolean showFuelData) {
        this.showFuelData = showFuelData;
    }

    public Boolean getShowExpenses() {
        return showExpenses;
    }

    public void setShowExpenses(Boolean showExpenses) {
        this.showExpenses = showExpenses;
    }

    public Boolean getShowStatistics() {
        return showStatistics;
    }

    public void setShowStatistics(Boolean showStatistics) {
        this.showStatistics = showStatistics;
    }
}
