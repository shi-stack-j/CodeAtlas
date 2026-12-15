package com.codeatlas.repository;

import com.codeatlas.entity.EmailOtpChallenge;
import com.codeatlas.entity.OtpPurpose;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface EmailOtpChallengeRepository extends JpaRepository<EmailOtpChallenge, UUID> {

    Optional<EmailOtpChallenge> findByIdAndEmailAndPurpose(UUID id, String email, OtpPurpose purpose);

    Optional<EmailOtpChallenge> findTopByEmailAndPurposeAndConsumedFalseAndInvalidatedFalseOrderByCreatedAtDesc(
            String email,
            OtpPurpose purpose
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE EmailOtpChallenge c
               SET c.invalidated = true, c.updatedAt = :now
             WHERE c.email = :email
               AND c.purpose = :purpose
               AND c.consumed = false
               AND c.invalidated = false
            """)
    int invalidateActiveChallenges(
            @Param("email") String email,
            @Param("purpose") OtpPurpose purpose,
            @Param("now") Instant now
    );
}
