package com.fuelytics.backend.entity;

import java.time.Instant;

import com.fuelytics.backend.notification.InAppNotification;

import jakarta.persistence.*;

@Entity
@Table(name = "notifications")
public class UserNotification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Integer userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private InAppNotification.Type type;

    @Column(name = "reference_id", nullable = false)
    private Integer referenceId;

    @Column(nullable = false)
    private String label;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "read_at")
    private Instant readAt;

    protected UserNotification() {}

    public UserNotification(InAppNotification event, Instant createdAt) {
        this.userId = event.userId();
        this.type = event.type();
        this.referenceId = event.referenceId();
        this.label = event.label();
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public InAppNotification.Type getType() { return type; }
    public Integer getReferenceId() { return referenceId; }
    public String getLabel() { return label; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReadAt() { return readAt; }
}
