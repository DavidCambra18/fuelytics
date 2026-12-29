package com.fuelytics.backend.controller;

import java.security.Principal;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fuelytics.backend.service.UserNotificationService;

@RestController
@RequestMapping("/api/notifications")
public class UserNotificationController {
    private final UserNotificationService notifications;

    public UserNotificationController(UserNotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public UserNotificationService.Inbox getInbox(Principal principal, @org.springframework.web.bind.annotation.RequestParam(defaultValue = "1") int page) {
        return notifications.getInbox(principal.getName(), page);
    }

    @PutMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(Principal principal, @PathVariable Long id) {
        notifications.markRead(principal.getName(), id);
    }

    @PutMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead(Principal principal) {
        notifications.markAllRead(principal.getName());
    }
}
