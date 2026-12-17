package com.codeatlas.repository;

import com.codeatlas.dto.UserResponse;
import com.codeatlas.entity.Role;
import com.codeatlas.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    record UserAuthProjection(UUID id, Role role, boolean enabled) {
    }

    @Query("SELECT new com.codeatlas.repository.UserRepository$UserAuthProjection(u.id, u.role, u.enabled) FROM User u WHERE u.id = :id")
    Optional<UserAuthProjection> findAuthProjectionById(@Param("id") UUID id);

    @Query("""
            SELECT new com.codeatlas.dto.UserResponse(
                u.id, u.name, u.email, u.role, u.enabled, u.createdAt, u.updatedAt
            )
            FROM User u
            WHERE u.id = :id
            """)
    Optional<UserResponse> findUserProfileById(@Param("id") UUID id);

    Optional<User> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.email = :email")
    Optional<User> findByEmailForUpdate(@Param("email") String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByEmail(String email);
}
