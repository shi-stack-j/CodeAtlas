package com.codeatlas.repository;

import com.codeatlas.entity.EmailOtpDailyQuota;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface EmailOtpDailyQuotaRepository extends JpaRepository<EmailOtpDailyQuota, UUID> {

    Optional<EmailOtpDailyQuota> findByEmailAndUtcDate(String email, LocalDate utcDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT q FROM EmailOtpDailyQuota q WHERE q.email = :email AND q.utcDate = :utcDate")
    Optional<EmailOtpDailyQuota> findByEmailAndUtcDateForUpdate(
            @Param("email") String email,
            @Param("utcDate") LocalDate utcDate
    );
}
