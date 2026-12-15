package com.codeatlas.service;

import com.codeatlas.entity.EmailOtpDailyQuota;
import com.codeatlas.exception.TooManyRequestsException;
import com.codeatlas.repository.EmailOtpDailyQuotaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

/**
 * Enforces the strict per-email daily UTC OTP quota (default 5/day across all flows)
 * using row-level locking in MySQL so concurrent requests cannot bypass the limit.
 */
@Service
public class OtpQuotaService {

    private final EmailOtpDailyQuotaRepository quotaRepository;
    private final OtpQuotaRowInitializer rowInitializer;
    private final int dailyLimitPerEmail;
    private final Clock clock;

    @Autowired
    public OtpQuotaService(
            EmailOtpDailyQuotaRepository quotaRepository,
            OtpQuotaRowInitializer rowInitializer,
            @Value("${app.otp.daily-limit-per-email:5}") int dailyLimitPerEmail
    ) {
        this(quotaRepository, rowInitializer, dailyLimitPerEmail, Clock.systemUTC());
    }

    OtpQuotaService(
            EmailOtpDailyQuotaRepository quotaRepository,
            OtpQuotaRowInitializer rowInitializer,
            int dailyLimitPerEmail,
            Clock clock
    ) {
        this.quotaRepository = quotaRepository;
        this.rowInitializer = rowInitializer;
        this.dailyLimitPerEmail = Math.max(1, dailyLimitPerEmail);
        this.clock = clock;
    }

    public record QuotaReservation(int dailyLimit, int sentCount, int remainingQuota, LocalDate quotaDate) {
    }

    /**
     * Ensures today's UTC quota row exists BEFORE any locking SELECT ... FOR UPDATE runs,
     * preventing MySQL InnoDB gap locks from blocking REQUIRES_NEW inserts.
     */
    public LocalDate ensureTodayQuotaRow(String normalizedEmail) {
        LocalDate todayUtc = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        if (quotaRepository.findByEmailAndUtcDate(normalizedEmail, todayUtc).isEmpty()) {
            rowInitializer.ensureRowExists(normalizedEmail, todayUtc);
        }
        return todayUtc;
    }

    /**
     * Acquires a pessimistic row lock on the existing (email, quotaDate) quota row.
     */
    public EmailOtpDailyQuota lockQuotaRow(String normalizedEmail, LocalDate quotaDate) {
        Optional<EmailOtpDailyQuota> locked =
                quotaRepository.findByEmailAndUtcDateForUpdate(normalizedEmail, quotaDate);
        if (locked.isPresent()) {
            return locked.get();
        }
        throw new IllegalStateException("Unable to lock daily OTP quota row");
    }

    /**
     * Atomically checks and increments the reserved daily slot on an already-locked quota row.
     */
    public QuotaReservation incrementLockedQuota(EmailOtpDailyQuota quota) {
        if (quota.getSentCount() >= dailyLimitPerEmail) {
            throw new TooManyRequestsException(
                    "Daily OTP limit reached (maximum " + dailyLimitPerEmail
                            + " verification emails per UTC day). Your quota resets at 00:00 UTC."
            );
        }

        int updatedCount = quota.getSentCount() + 1;
        quota.setSentCount(updatedCount);
        quota.setLastSentAt(Instant.now(clock));
        quotaRepository.saveAndFlush(quota);

        return new QuotaReservation(
                dailyLimitPerEmail,
                updatedCount,
                Math.max(0, dailyLimitPerEmail - updatedCount),
                quota.getUtcDate()
        );
    }

    /**
     * Atomically reserves one OTP email slot for the normalized email on the current UTC date.
     */
    @Transactional
    public QuotaReservation reserveDailySlot(String normalizedEmail) {
        LocalDate todayUtc = ensureTodayQuotaRow(normalizedEmail);
        EmailOtpDailyQuota quota = lockQuotaRow(normalizedEmail, todayUtc);
        return incrementLockedQuota(quota);
    }

    /**
     * Compensates a previously reserved daily slot when external email delivery fails.
     */
    @Transactional
    public void releaseReservedSlot(String normalizedEmail, LocalDate quotaDate) {
        quotaRepository.findByEmailAndUtcDateForUpdate(normalizedEmail, quotaDate).ifPresent(quota -> {
            if (quota.getSentCount() > 0) {
                quota.setSentCount(quota.getSentCount() - 1);
                quotaRepository.saveAndFlush(quota);
            }
        });
    }

    public int getDailyLimitPerEmail() {
        return dailyLimitPerEmail;
    }
}
