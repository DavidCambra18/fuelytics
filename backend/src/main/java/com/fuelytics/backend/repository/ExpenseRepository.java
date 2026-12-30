package com.fuelytics.backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.fuelytics.backend.entity.Expense;

public interface ExpenseRepository extends JpaRepository<Expense, Integer> {

    interface BadgeCounts {
        long getTotal();
        long getCategories();
        long getPlanned();
        long getMaintenance();
    }

    @Query("SELECT count(e) AS total, count(distinct e.type) AS categories, " +
           "count(case when e.nextMaintenanceKm > 0 or e.nextMaintenanceDate is not null then 1 end) AS planned, " +
           "coalesce(sum(case when e.type in :types then 1 else 0 end), 0) AS maintenance " +
           "FROM Expense e WHERE e.vehicle.id = :id")
    BadgeCounts badgeCounts(@Param("id") Integer id,
            @Param("types") java.util.Set<com.fuelytics.backend.entity.enums.ExpenseType> types);

    interface DailyCost {
        java.time.LocalDate getDate();
        com.fuelytics.backend.entity.enums.ExpenseType getType();
        java.math.BigDecimal getCost();
    }

    @Query("SELECT e.date AS date, e.type AS type, SUM(e.cost) AS cost FROM Expense e " +
           "WHERE e.vehicle.id = :id GROUP BY e.date, e.type ORDER BY e.date")
    List<DailyCost> dailyCosts(@Param("id") Integer id);

    @Query("SELECT e FROM Expense e WHERE e.vehicle.id = :vehicleId ORDER BY e.date DESC")
    List<Expense> findByVehicleIdOrderByDateDesc(@Param("vehicleId") Integer vehicleId);

    org.springframework.data.domain.Page<Expense> findByVehicleId(Integer vehicleId, org.springframework.data.domain.Pageable pageable);

    // Compare category names so reading existing history also works before the enum migration.
    @Query("""
            SELECT SUM(CASE WHEN cast(e.type as String) NOT IN ('vehicle_purchase', 'vehicle_sale') THEN e.cost END) AS totalCost,
                MIN(CASE WHEN cast(e.type as String) NOT IN ('vehicle_purchase', 'vehicle_sale') THEN e.date END) AS firstOperatingDate,
                MAX(CASE WHEN cast(e.type as String) NOT IN ('vehicle_purchase', 'vehicle_sale') THEN e.date END) AS lastOperatingDate,
                MIN(e.date) AS startDate, MAX(e.date) AS endDate,
                SUM(CASE WHEN cast(e.type as String) NOT IN ('vehicle_purchase', 'vehicle_sale')
                    AND e.date >= :yearStart AND e.date < :yearEnd THEN e.cost ELSE 0 END) AS yearlyCost,
                SUM(CASE WHEN cast(e.type as String) = 'vehicle_purchase' THEN e.cost WHEN cast(e.type as String) = 'vehicle_sale' THEN -e.cost END) AS ownershipCost
            FROM Expense e WHERE e.vehicle.id = :vehicleId
            """)
    com.fuelytics.backend.dto.ExpenseTotals totals(@Param("vehicleId") Integer vehicleId,
            @Param("yearStart") java.time.LocalDate yearStart, @Param("yearEnd") java.time.LocalDate yearEnd);

}
