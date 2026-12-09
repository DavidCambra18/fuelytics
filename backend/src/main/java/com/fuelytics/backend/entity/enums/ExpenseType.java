package com.fuelytics.backend.entity.enums;

public enum ExpenseType {
    maintenance,
    repair,
    insurance,
    fines,
    oil,
    toll,
    washing,
    taxes,
    inspection,
    homologation,
    tuning,
    tire_change,
    financing,
    spare_parts,
    parking,
    matriculation,
    vehicle_purchase,
    vehicle_sale;

    public boolean isOwnershipTransaction() {
        return this == vehicle_purchase || this == vehicle_sale;
    }
}
