package com.fuelytics.backend.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

import com.fuelytics.backend.dto.UserBadgeResponseDTO;
import com.fuelytics.backend.entity.User;
import com.fuelytics.backend.entity.UserBadge;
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
    private final ExpenseRepository expenseRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher events;

    public BadgeService(UserBadgeRepository userBadgeRepository,
            BadgeRepository badgeRepository,
            ExpenseRepository expenseRepository,
            UserRepository userRepository, ApplicationEventPublisher events) {
        this.userBadgeRepository = userBadgeRepository;
        this.badgeRepository = badgeRepository;
        this.expenseRepository = expenseRepository;
        this.userRepository = userRepository;
        this.events = events;
    }

    @Transactional
    public void checkFuelingBadges(User user, Vehicle vehicle) {
        int fuelingCount = vehicle.getFuelEntriesCount() == null ? 0 : vehicle.getFuelEntriesCount();

        if (fuelingCount >= 10) {
            awardBadgeIfNotExists(user, vehicle, "fuel");
        }

        var unit = ConsumptionCalculator.measurementFor(vehicle.getVehicleEnergyType());
        boolean litersPer100 = vehicle.getVehicleType() != com.fuelytics.backend.entity.enums.VehicleType.agricultural
                && unit != ConsumptionCalculator.Measurement.ELECTRICITY
                && unit != ConsumptionCalculator.Measurement.HYDROGEN
                && unit != ConsumptionCalculator.Measurement.GAS_MASS;
        if (litersPer100 && fuelingCount >= 5 && vehicle.getAvgConsumption() != null && vehicle.getAvgConsumption() <= 5.0) {
            awardBadgeIfNotExists(user, vehicle, "leaf");
        }
    }

    @Transactional
    public void checkExpenseBadges(User user, Vehicle vehicle) {
        var counts = expenseRepository.badgeCounts(vehicle.getId(), java.util.Set.of(ExpenseType.maintenance, ExpenseType.tire_change));
        if (counts.getTotal() >= 10) awardBadgeIfNotExists(user, vehicle, "receipt");
        if (counts.getMaintenance() >= 5) awardBadgeIfNotExists(user, vehicle, "wrench");
    }

    private void awardBadgeIfNotExists(User user, Vehicle vehicle, String icon) {
        badgeRepository.findFirstByIconNameOrderByIdAsc(icon).ifPresent(badge -> {
            if (userBadgeRepository.existsByUserIdAndBadgeId(user.getId(), badge.getId())) return;
            UserBadge earned = new UserBadge();
            earned.setUser(user);
            earned.setBadge(badge);
            earned.setVehicle(vehicle);
            earned.setEarnedDate(LocalDate.now());
            userBadgeRepository.save(earned);
            events.publishEvent(new InAppNotification(user.getId(), InAppNotification.Type.BADGE_EARNED,
                    badge.getId(), badge.getName()));
        });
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
