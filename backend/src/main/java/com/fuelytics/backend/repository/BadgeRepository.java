package com.fuelytics.backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.fuelytics.backend.entity.Badge;

@Repository
public interface BadgeRepository extends JpaRepository<Badge, Integer> {
    java.util.Optional<Badge> findFirstByIconNameOrderByIdAsc(String iconName);
}