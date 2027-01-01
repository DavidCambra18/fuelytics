package com.fuelytics.backend.repository;

import java.util.List;

import com.fuelytics.backend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;

public interface UserRepository extends JpaRepository<User, Integer> {

    boolean existsByEmail(String email);

    // Keep the insert atomic even if another registration wins after the availability check.
    @Modifying
    @Query(value = """
            INSERT INTO users (username, email, password, first_name, last_name, profile_public)
            VALUES (:username, :email, :passwordHash, :firstName, :lastName, false)
            ON CONFLICT (email) DO NOTHING
            """, nativeQuery = true)
    int registerIfEmailAvailable(@Param("username") String username, @Param("email") String email,
            @Param("passwordHash") String passwordHash, @Param("firstName") String firstName,
            @Param("lastName") String lastName);

    boolean existsByUsername(String username);

    boolean existsByUsernameAndIdNot(String username, Integer id);

    User findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.email = :email")
    User findByEmailForUpdate(@Param("email") String email);

    User findByUsername(String username);

    @Query("SELECT u FROM User u "
            + "WHERE u.id != :currentUserId "
            + "AND LOCATE(LOWER(:username), LOWER(u.username)) > 0 "
            + "ORDER BY u.username")
    List<User> searchByUsername(
            @Param("username") String username,
            @Param("currentUserId") Integer currentUserId,
            Pageable pageable);
}
