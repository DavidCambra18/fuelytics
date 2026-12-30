package com.fuelytics.backend.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fuelytics.backend.entity.UserNotification;
import com.fuelytics.backend.dto.MaintenanceReminderResponseDTO;
import com.fuelytics.backend.entity.User;
import com.fuelytics.backend.notification.InAppNotification;
import com.fuelytics.backend.notification.InAppNotification.Type;
import com.fuelytics.backend.repository.UserNotificationRepository;
import com.fuelytics.backend.repository.UserRepository;

@Service
public class UserNotificationService {
    private final UserNotificationRepository notifications;
    private final UserRepository users;
    private final MaintenanceReminderService reminders;

    public UserNotificationService(UserNotificationRepository notifications, UserRepository users,
            MaintenanceReminderService reminders) {
        this.notifications = notifications;
        this.users = users;
        this.reminders = reminders;
    }

    @EventListener
    @Transactional
    public void record(InAppNotification event) {
        if (event.type() == Type.BADGE_EARNED) {
            int inserted = notifications.recordBadgeOnce(event.userId(), event.referenceId(), event.label(), Instant.now());
            if (inserted == 1 && RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes request
                    && request.getResponse() != null) {
                request.getResponse().addHeader("X-Fuelytics-Badge",
                        URLEncoder.encode(event.label(), StandardCharsets.UTF_8));
            }
            return;
        }
        notifications.save(new UserNotification(event, Instant.now()));
    }

    @Transactional
    public Inbox getInbox(String email) {
        return getInbox(email, 1);
    }

    @Transactional
    public Inbox getInbox(String email, int page) {
        if (page < 1 || page > Integer.MAX_VALUE / 20) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Página no válida");
        // Serialize inbox refreshes for this user so simultaneous tabs cannot create duplicate notices.
        Integer userId = requireUserId(users.findByEmailForUpdate(email));
        var due = reminders.dueForUser(userId).stream()
                .collect(Collectors.toMap(MaintenanceReminderResponseDTO::id, reminder -> reminder));
        syncMaintenanceNotices(userId, due);
        var slice = notifications.findByUserIdOrderByCreatedAtDescIdDesc(userId,
                org.springframework.data.domain.PageRequest.of(page - 1, 20));
        List<Notice> items = slice
                .stream().map(notification -> Notice.from(notification, notification.getType() == Type.MAINTENANCE_DUE
                        ? due.get(notification.getReferenceId()) : null)).toList();
        return new Inbox(items, notifications.countByUserIdAndReadAtIsNull(userId), page, slice.hasNext());
    }

    private void syncMaintenanceNotices(Integer userId, Map<Integer, MaintenanceReminderResponseDTO> due) {
        var existing = notifications.findByUserIdAndType(userId, Type.MAINTENANCE_DUE);
        var stale = existing.stream().filter(notice -> !due.containsKey(notice.getReferenceId())).toList();
        if (!stale.isEmpty()) notifications.deleteAllInBatch(stale);
        var notifiedIds = existing.stream().map(UserNotification::getReferenceId).collect(Collectors.toSet());
        Instant now = Instant.now();
        for (var reminder : due.values()) {
            if (!notifiedIds.contains(reminder.id())) {
                notifications.save(new UserNotification(
                        new InAppNotification(userId, Type.MAINTENANCE_DUE, reminder.id(), reminder.title()), now));
            }
        }
    }

    @Transactional
    public void markRead(String email, Long id) {
        notifications.markRead(requireUserId(users.findByEmail(email)), id, Instant.now());
    }

    @Transactional
    public void markAllRead(String email) {
        notifications.markAllRead(requireUserId(users.findByEmail(email)), Instant.now());
    }

    @Scheduled(cron = "0 0 3 * * *", zone = "Europe/Madrid")
    @Transactional
    public void deleteExpired() {
        Instant now = Instant.now();
        notifications.deleteExpired(now.minus(90, ChronoUnit.DAYS), now.minus(180, ChronoUnit.DAYS),
                Type.MAINTENANCE_DUE);
    }

    private Integer requireUserId(User user) {
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado");
        }
        return user.getId();
    }

    public record Inbox(List<Notice> items, long unreadCount, int page, boolean hasNext) {}

    public record Notice(Long id, InAppNotification.Type type, Integer referenceId,
            String label, Instant createdAt, Instant readAt, Integer vehicleId, boolean overdue) {
        private static Notice from(UserNotification notification, MaintenanceReminderResponseDTO reminder) {
            boolean overdue = reminder != null
                    && ((reminder.remainingDays() != null && reminder.remainingDays() <= 0)
                    || (reminder.remainingKm() != null && reminder.remainingKm() <= 0));
            return new Notice(notification.getId(), notification.getType(), notification.getReferenceId(),
                    reminder == null ? notification.getLabel() : reminder.title(),
                    notification.getCreatedAt(), notification.getReadAt(),
                    reminder == null ? null : reminder.vehicleId(), overdue);
        }
    }
}
