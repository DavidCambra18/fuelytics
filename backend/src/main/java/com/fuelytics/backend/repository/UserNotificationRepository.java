package com.fuelytics.backend.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.fuelytics.backend.entity.UserNotification;
import com.fuelytics.backend.notification.InAppNotification.Type;

public interface UserNotificationRepository extends JpaRepository<UserNotification, Long> {
    org.springframework.data.domain.Slice<UserNotification> findByUserIdOrderByCreatedAtDescIdDesc(
            Integer userId, org.springframework.data.domain.Pageable pageable);

    @Modifying
    @Query(value = """
            INSERT INTO notifications (user_id, type, reference_id, label, created_at)
            VALUES (?1, 'BADGE_EARNED', ?2, ?3, ?4)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int recordBadgeOnce(Integer userId, Integer badgeId, String label, Instant createdAt);

    long countByUserIdAndReadAtIsNull(Integer userId);

    List<UserNotification> findByUserIdAndType(Integer userId, Type type);

    @Modifying
    @Query("""
            update UserNotification n set n.readAt = :readAt
            where n.userId = :userId and n.id = :id and n.readAt is null
            """)
    void markRead(Integer userId, Long id, Instant readAt);

    @Modifying
    @Query("""
            update UserNotification n set n.readAt = :readAt
            where n.userId = :userId and n.readAt is null
            """)
    void markAllRead(Integer userId, Instant readAt);

    @Modifying
    @Query("""
            delete from UserNotification n
            where n.type <> :retainedType
              and ((n.readAt is not null and n.createdAt < :readCutoff)
                or (n.readAt is null and n.createdAt < :unreadCutoff))
            """)
    void deleteExpired(Instant readCutoff, Instant unreadCutoff, Type retainedType);
}
