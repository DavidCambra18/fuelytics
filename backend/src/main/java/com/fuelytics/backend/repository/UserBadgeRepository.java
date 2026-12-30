package com.fuelytics.backend.repository;

import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.fuelytics.backend.entity.UserBadge;

@Repository
public interface UserBadgeRepository extends JpaRepository<UserBadge, Integer> {
    List<UserBadge> findByUserId(Integer userId);

    @Modifying
    @Query(value = """
            INSERT INTO user_badges (user_id, badge_id, vehicle_id, earned_date)
            VALUES (?1, ?2, ?3, ?4)
            ON CONFLICT (user_id, badge_id) DO NOTHING
            """, nativeQuery = true)
    int awardOnce(Integer userId, Integer badgeId, Integer vehicleId, java.time.LocalDate date);
}