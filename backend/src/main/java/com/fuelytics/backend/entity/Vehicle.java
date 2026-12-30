package com.fuelytics.backend.entity;

import com.fuelytics.backend.entity.enums.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "vehicles")
public class Vehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "vehicle_type", columnDefinition = "vehicle_type")
    private VehicleType vehicleType;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "vehicle_energy_type", columnDefinition = "vehicle_energy_type")
    private VehicleEnergyType vehicleEnergyType;

    @Column(nullable = false)
    private String brand;

    @Column(nullable = false)
    private String model;

    @Column(nullable = false)
    private int power;

    private Integer cc;

    @Column(nullable = false)
    private int year;

    private Integer odometer;

    @Column(length = 20)
    private String plate;

    @Column(name = "tank_capacity", nullable = false)
    private BigDecimal tankCapacity;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "gearbox", columnDefinition = "gearbox_type")
    private GearboxType gearbox;

    @Column(name = "official_consumption")
    private BigDecimal officialConsumption;

    @Column(name = "avg_consumption")
    private Double avgConsumption;

    @Column(name = "fuel_entries_count")
    private Integer fuelEntriesCount;

    private Boolean isPublic = false;
    private Boolean showFuelData = true;
    private Boolean showStationBrand = false;
    private Boolean showExpenses = false;
    private Boolean showStatistics = true;

    private LocalDateTime createdAt = LocalDateTime.now();

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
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

    public String getPlate() {
        return plate;
    }

    public void setPlate(String plate) {
        this.plate = plate;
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

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
