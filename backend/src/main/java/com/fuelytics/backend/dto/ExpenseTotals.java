package com.fuelytics.backend.dto;
import java.math.BigDecimal;
import java.time.LocalDate;
public interface ExpenseTotals {
    BigDecimal getTotalCost();
    BigDecimal getYearlyCost();
    BigDecimal getOwnershipCost();
    LocalDate getFirstOperatingDate();
    LocalDate getLastOperatingDate();
    LocalDate getStartDate();
    LocalDate getEndDate();
}
