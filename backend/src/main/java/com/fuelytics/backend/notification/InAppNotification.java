package com.fuelytics.backend.notification;

public record InAppNotification(Integer userId, Type type, Integer referenceId, String label) {
    public enum Type {
        BADGE_EARNED, FRIEND_REQUEST, FRIEND_ACCEPTED, MAINTENANCE_DUE
    }
}
