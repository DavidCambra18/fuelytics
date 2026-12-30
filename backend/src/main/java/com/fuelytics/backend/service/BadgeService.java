package com.fuelytics.backend.service;

import com.fuelytics.backend.repository.FuelingRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import com.fuelytics.backend.repository.VehicleRepository;

import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

import com.fuelytics.backend.dto.UserBadgeResponseDTO;
import com.fuelytics.backend.entity.User;
import com.fuelytics.backend.entity.Badge;
import com.fuelytics.backend.entity.Vehicle;
import com.fuelytics.backend.entity.enums.ExpenseType;
import com.fuelytics.backend.notification.InAppNotification;
import com.fuelytics.backend.repository.BadgeRepository;
import com.fuelytics.backend.repository.ExpenseRepository;
import com.fuelytics.backend.repository.UserBadgeRepository;
import com.fuelytics.backend.repository.UserRepository;

@Service
public class BadgeService {

    private final UserBadgeRepository userBadgeRepository;
    private final BadgeRepository badgeRepository;
    private final FuelingRepository fuelingRepository;
    private final ExpenseRepository expenseRepository;
    private final VehicleRepository vehicles;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher events;

    public BadgeService(UserBadgeRepository userBadgeRepository,
            BadgeRepository badgeRepository,
            ExpenseRepository expenseRepository, FuelingRepository fuelingRepository,
            UserRepository userRepository, ApplicationEventPublisher events, VehicleRepository vehicles) {
        this.vehicles = vehicles;
        this.userBadgeRepository = userBadgeRepository;
        this.badgeRepository = badgeRepository;
        this.expenseRepository = expenseRepository;
        this.userRepository = userRepository;
        this.events = events;
        this.fuelingRepository = fuelingRepository;
    }

    public record Progress(String iconName, String name, String description, long current,
                           long target, String vehicle, LocalDate earnedDate) {}

    private record Goal(String icon, long current, long target, String instruction) {
        boolean complete() { return current >= target; }
    }

    private List<Goal> goals(Vehicle vehicle) {
        int fuel = vehicle == null || vehicle.getFuelEntriesCount() == null ? 0 : vehicle.getFuelEntriesCount();
        var stats = vehicle == null ? null : fuelingRepository.badgeStats(vehicle.getId());
        var counts = vehicle == null ? null : expenseRepository.badgeCounts(vehicle.getId(),
                java.util.Set.of(ExpenseType.maintenance, ExpenseType.tire_change));
        long expenses = counts == null ? 0 : counts.getTotal();
        boolean eligible = vehicle != null && measuresLiters(vehicle);
        Double avg = eligible ? vehicle.getAvgConsumption() : null;
        long efficiency = eligible ? Math.min(fuel, 5) + (fuel >= 5 && avg != null && avg <= 5 ? 1 : 0) : 0;
        String book = fuel > 0 ? "Añade un gasto al mismo vehículo." :
                expenses > 0 ? "Añade un repostaje o recarga al mismo vehículo." :
                "Registra un gasto y un repostaje o recarga.";
        return List.of(
            new Goal("flag", fuel, 1, "Registra tu primer repostaje o recarga."),
            new Goal("fuel", fuel, 10, "Registra 10 repostajes o recargas."),
            new Goal("compass", stats == null ? 0 : stats.getStations(), 5, "Selecciona 5 estaciones distintas al registrar repostajes o recargas."),
            new Goal("calendar", stats == null ? 0 : stats.getMonths(), 6, "Registra repostajes o recargas en 6 meses distintos."),
            new Goal("gauge", stats == null ? 0 : stats.getDetailed(), 3, "Anota el consumo de a bordo en 3 registros."),
            new Goal("route", stats == null ? 0 : stats.getRoutes(), 1, "Marca ciudad, carretera y autopista en un mismo registro."),
            new Goal("leaf", efficiency, 6, "Registra 5 repostajes y consigue una media de 5 L/100 km o menos."
                    + (avg == null ? "" : String.format(java.util.Locale.forLanguageTag("es"), " Media actual de %.2f L/100 km.", avg))),
            new Goal("book", (fuel > 0 ? 1 : 0) + (expenses > 0 ? 1 : 0), 2, book),
            new Goal("receipt", expenses, 10, "Registra 10 gastos."),
            new Goal("chart", counts == null ? 0 : counts.getCategories(), 4, "Registra gastos de 4 categorías distintas."),
            new Goal("bell", counts == null ? 0 : counts.getPlanned(), 1, "Indica la fecha o el kilometraje del próximo mantenimiento en un gasto."),
            new Goal("wrench", counts == null ? 0 : counts.getMaintenance(), 5, "Registra 5 mantenimientos o cambios de neumáticos.")
        );
    }

    private boolean measuresLiters(Vehicle vehicle) {
        var unit = ConsumptionCalculator.measurementFor(vehicle.getVehicleEnergyType());
        boolean litersPer100 = vehicle.getVehicleType() != com.fuelytics.backend.entity.enums.VehicleType.agricultural
                && unit != ConsumptionCalculator.Measurement.ELECTRICITY
                && unit != ConsumptionCalculator.Measurement.HYDROGEN
                && unit != ConsumptionCalculator.Measurement.GAS_MASS;
        return litersPer100;
    }

    @Transactional(readOnly = true)
    public List<Progress> progress(String email) {
        return progress(email, false);
    }

    @Transactional
    public List<Progress> syncProgress(String email) {
        return progress(email, true);
    }

    private List<Progress> progress(String email, boolean sync) {
        Map<String, Vehicle> completed = new HashMap<>();
        User user = userRepository.findByEmail(email);
        Map<String, Progress> best = new HashMap<>();
        for (var goal : goals(null)) {
            best.put(goal.icon(), new Progress(goal.icon(), null, goal.instruction(), 0, goal.target(), null, null));
        }
        for (var vehicle : vehicles.findByUserId(user.getId())) {
            for (var goal : goals(vehicle)) {
                if (goal.complete()) completed.putIfAbsent(goal.icon(), vehicle);
                if (goal.current() > best.get(goal.icon()).current()) {
                    best.put(goal.icon(), new Progress(goal.icon(), null, goal.instruction(),
                            Math.min(goal.current(), goal.target()), goal.target(),
                            vehicle.getBrand() + " " + vehicle.getModel(), null));
                }
            }
        }
        Map<Integer, LocalDate> earned = new HashMap<>();
        for (var award : userBadgeRepository.findByUserId(user.getId())) {
            earned.put(award.getBadge().getId(), award.getEarnedDate());
        }
        var catalog = badgeRepository.findAll();
        if (sync) {
            boolean refresh = false;
            for (var badge : catalog) {
                var vehicle = completed.get(badge.getIconName());
                if (vehicle != null && !earned.containsKey(badge.getId())) {
                    award(user, vehicle, badge);
                    refresh = true;
                }
            }
            if (refresh) {
                for (var award : userBadgeRepository.findByUserId(user.getId())) {
                    earned.put(award.getBadge().getId(), award.getEarnedDate());
                }
            }
        }
        return catalog.stream()
                .filter(b -> best.containsKey(b.getIconName()) || earned.containsKey(b.getId()))
                .map(b -> {
                    var date = earned.get(b.getId());
                    if (date != null) return new Progress(b.getIconName(), b.getName(), b.getDescription(), 1, 1, null, date);
                    var p = best.get(b.getIconName());
                    return new Progress(p.iconName(), b.getName(), p.description(), p.current(), p.target(), p.vehicle(), null);
                }).toList();
    }

    @Transactional
    public void checkFuelingBadges(User user, Vehicle vehicle) {
        checkBadges(user, vehicle);
    }

    @Transactional
    public void checkExpenseBadges(User user, Vehicle vehicle) {
        checkBadges(user, vehicle);
    }

    private void checkBadges(User user, Vehicle vehicle) {
        for (var goal : goals(vehicle)) {
            if (goal.complete()) awardBadgeIfNotExists(user, vehicle, goal.icon());
        }
    }

    private void awardBadgeIfNotExists(User user, Vehicle vehicle, String icon) {
        badgeRepository.findFirstByIconNameOrderByIdAsc(icon).ifPresent(badge -> award(user, vehicle, badge));
    }

    private void award(User user, Vehicle vehicle, Badge badge) {
        if (userBadgeRepository.awardOnce(user.getId(), badge.getId(), vehicle.getId(), LocalDate.now()) == 1) {
            events.publishEvent(new InAppNotification(user.getId(), InAppNotification.Type.BADGE_EARNED,
                    badge.getId(), badge.getName()));
        }
    }

    public List<UserBadgeResponseDTO> getUserBadges(String email) {
        User user = userRepository.findByEmail(email);

        return userBadgeRepository.findByUserId(user.getId())
                .stream()
                .map(ub -> {
                    UserBadgeResponseDTO dto = new UserBadgeResponseDTO();
                    dto.setName(ub.getBadge().getName());
                    dto.setDescription(ub.getBadge().getDescription());
                    dto.setIconName(ub.getBadge().getIconName());
                    dto.setEarnedDate(ub.getEarnedDate());
                    return dto;
                })
                .toList();
    }

    public List<UserBadgeResponseDTO> getUserBadgesByUsername(String username) {
    User user = userRepository.findByUsername(username);
    if (user == null) {
        throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND, "Usuario no encontrado");
    }
    if (!Boolean.TRUE.equals(user.getProfilePublic())) {
        throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.FORBIDDEN, "Este perfil es privado");
    }
    
    return userBadgeRepository.findByUserId(user.getId())
            .stream()
            .map(ub -> {
                UserBadgeResponseDTO dto = new UserBadgeResponseDTO();
                dto.setName(ub.getBadge().getName());
                dto.setDescription(ub.getBadge().getDescription());
                dto.setIconName(ub.getBadge().getIconName());
                dto.setEarnedDate(ub.getEarnedDate());
                return dto;
            })
            .toList();
}
}
