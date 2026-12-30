package com.fuelytics.backend.service;

import static org.mockito.Mockito.*;

import com.fuelytics.backend.entity.User;
import com.fuelytics.backend.entity.Vehicle;
import com.fuelytics.backend.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class BadgeServiceTest {
    private final BadgeRepository badges = mock(BadgeRepository.class);
    private final ExpenseRepository expenses = mock(ExpenseRepository.class);
    private final FuelingRepository fuelings = mock(FuelingRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final VehicleRepository vehicles = mock(VehicleRepository.class);
    private final UserBadgeRepository awards = mock(UserBadgeRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final BadgeService service = new BadgeService(awards, badges,
            expenses, fuelings, users, events, vehicles);
    private final Vehicle vehicle = new Vehicle();
    private final User user = new User();

    @Test
    void fuelingAfterExpense() {
        vehicle.setId(1);
        vehicle.setFuelEntriesCount(6);
        var stats = mock(FuelingRepository.BadgeStats.class);
        when(fuelings.badgeStats(1)).thenReturn(stats);
        when(stats.getMonths()).thenReturn(6L);
        when(stats.getStations()).thenReturn(5L);
        when(stats.getDetailed()).thenReturn(3L);
        when(stats.getRoutes()).thenReturn(1L);
        var counts = mock(ExpenseRepository.BadgeCounts.class);
        when(expenses.badgeCounts(eq(1), anySet())).thenReturn(counts);
        when(counts.getTotal()).thenReturn(1L);
        service.checkFuelingBadges(user, vehicle);
        for (String icon : new String[]{"flag", "calendar", "compass", "gauge", "route", "book"})
            verify(badges).findFirstByIconNameOrderByIdAsc(icon);
        verifyNoMoreInteractions(badges);
    }

    @Test
    void expenseAfterFueling() {
        vehicle.setId(1);
        vehicle.setFuelEntriesCount(1);
        var counts = mock(ExpenseRepository.BadgeCounts.class);
        when(expenses.badgeCounts(eq(1), anySet())).thenReturn(counts);
        when(counts.getTotal()).thenReturn(4L);
        when(counts.getCategories()).thenReturn(4L);
        when(counts.getPlanned()).thenReturn(1L);
        service.checkExpenseBadges(user, vehicle);
        for (String icon : new String[]{"flag", "chart", "bell", "book"})
            verify(badges).findFirstByIconNameOrderByIdAsc(icon);
        verifyNoMoreInteractions(badges);
    }

    @Test
    void progressUsesBestVehicleAndStartsAtZero() {
        when(users.findByEmail("me")).thenReturn(user);
        var badge = new com.fuelytics.backend.entity.Badge();
        badge.setIconName("fuel");
        when(badges.findAll()).thenReturn(java.util.List.of(badge));
        org.junit.jupiter.api.Assertions.assertEquals(0, service.progress("me").get(0).current());
        vehicle.setFuelEntriesCount(6);
        vehicle.setBrand("Seat");
        vehicle.setModel("Ibiza");
        Vehicle other = new Vehicle();
        other.setFuelEntriesCount(4);
        when(vehicles.findByUserId(user.getId())).thenReturn(java.util.List.of(vehicle, other));
        var progress = service.progress("me").get(0);
        org.junit.jupiter.api.Assertions.assertEquals(6, progress.current());
        org.junit.jupiter.api.Assertions.assertEquals(10, progress.target());
        org.junit.jupiter.api.Assertions.assertEquals("Seat Ibiza", progress.vehicle());
    }

    @Test
    void profileAwardsHistoricalEfficiencyOnce() {
        user.setId(7);
        vehicle.setId(8);
        vehicle.setFuelEntriesCount(5);
        vehicle.setAvgConsumption(5.0);
        var badge = new com.fuelytics.backend.entity.Badge();
        badge.setId(3);
        badge.setIconName("leaf");
        var earned = new com.fuelytics.backend.entity.UserBadge();
        earned.setBadge(badge);
        earned.setEarnedDate(java.time.LocalDate.now());
        when(users.findByEmail("me")).thenReturn(user);
        when(vehicles.findByUserId(7)).thenReturn(java.util.List.of(vehicle));
        when(badges.findAll()).thenReturn(java.util.List.of(badge));
        when(awards.findByUserId(7)).thenReturn(java.util.List.of()).thenReturn(java.util.List.of(earned));
        when(awards.awardOnce(eq(7), eq(3), eq(8), any())).thenReturn(1);

        for (int visit = 0; visit < 2; visit++) {
            var result = service.syncProgress("me").get(0);
            org.junit.jupiter.api.Assertions.assertEquals(earned.getEarnedDate(), result.earnedDate());
        }
        verify(awards).awardOnce(eq(7), eq(3), eq(8), any());
        verify(events).publishEvent(any(com.fuelytics.backend.notification.InAppNotification.class));
    }
}
