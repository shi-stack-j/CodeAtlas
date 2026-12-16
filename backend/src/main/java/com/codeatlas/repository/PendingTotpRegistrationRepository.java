package com.codeatlas.repository;

import com.codeatlas.entity.PendingTotpRegistration;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PendingTotpRegistrationRepository extends JpaRepository<PendingTotpRegistration, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PendingTotpRegistration p WHERE p.id = :id AND p.email = :email")
    Optional<PendingTotpRegistration> findByIdAndEmailForUpdate(
            @Param("id") UUID id,
            @Param("email") String email
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE PendingTotpRegistration p
               SET p.invalidated = true, p.updatedAt = :now
             WHERE p.email = :email
               AND p.consumed = false
               AND p.invalidated = false
            """)
    int invalidateActiveByEmail(@Param("email") String email, @Param("now") Instant now);
}
