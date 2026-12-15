package com.codeatlas.service;

import com.codeatlas.dto.OtpChallengeResponse;
import com.codeatlas.entity.EmailOtpChallenge;
import com.codeatlas.entity.OtpPurpose;
import com.codeatlas.exception.BadRequestException;
import com.codeatlas.exception.ExternalServiceException;
import com.codeatlas.exception.TooManyRequestsException;
import com.codeatlas.exception.UnauthorizedException;
import com.codeatlas.repository.EmailOtpChallengeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Generates, hashes, dispatches, resends, and verifies single-use 6-digit email OTP challenges.
 */
@Service
public class EmailOtpService {

    private static final Logger log = LoggerFactory.getLogger(EmailOtpService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final EmailOtpChallengeRepository challengeRepository;
    private final OtpQuotaService otpQuotaService;
    private final OtpEmailSender otpEmailSender;
    private final OtpIpRateLimiter ipRateLimiter;
    private final TransactionTemplate transactionTemplate;
    private final Executor otpEmailExecutor;
    private final long expirySeconds;
    private final long resendCooldownSeconds;
    private final int maxVerifyAttempts;
    private final long syncDispatchWaitMs;
    private final Clock clock;

    @Autowired
    public EmailOtpService(
            EmailOtpChallengeRepository challengeRepository,
            OtpQuotaService otpQuotaService,
            OtpEmailSender otpEmailSender,
            OtpIpRateLimiter ipRateLimiter,
            PlatformTransactionManager transactionManager,
            @Qualifier("otpEmailExecutor") Executor otpEmailExecutor,
            @Value("${app.otp.expiry-seconds:300}") long expirySeconds,
            @Value("${app.otp.resend-cooldown-seconds:60}") long resendCooldownSeconds,
            @Value("${app.otp.max-verify-attempts:5}") int maxVerifyAttempts,
            @Value("${app.otp.sync-dispatch-wait-ms:4000}") long syncDispatchWaitMs
    ) {
        this(
                challengeRepository,
                otpQuotaService,
                otpEmailSender,
                ipRateLimiter,
                new TransactionTemplate(transactionManager),
                otpEmailExecutor,
                expirySeconds,
                resendCooldownSeconds,
                maxVerifyAttempts,
                syncDispatchWaitMs,
                Clock.systemUTC()
        );
    }

    EmailOtpService(
            EmailOtpChallengeRepository challengeRepository,
            OtpQuotaService otpQuotaService,
            OtpEmailSender otpEmailSender,
            OtpIpRateLimiter ipRateLimiter,
            TransactionTemplate transactionTemplate,
            Executor otpEmailExecutor,
            long expirySeconds,
            long resendCooldownSeconds,
            int maxVerifyAttempts,
            long syncDispatchWaitMs,
            Clock clock
    ) {
        this.challengeRepository = challengeRepository;
        this.otpQuotaService = otpQuotaService;
        this.otpEmailSender = otpEmailSender;
        this.ipRateLimiter = ipRateLimiter;
        this.transactionTemplate = transactionTemplate;
        this.otpEmailExecutor = otpEmailExecutor;
        this.expirySeconds = Math.max(60L, expirySeconds);
        this.resendCooldownSeconds = Math.max(10L, resendCooldownSeconds);
        this.maxVerifyAttempts = Math.max(1, maxVerifyAttempts);
        this.syncDispatchWaitMs = Math.max(0L, syncDispatchWaitMs);
        this.clock = clock;
    }

    private record PreparedChallenge(
            UUID challengeId,
            String rawOtp,
            OtpQuotaService.QuotaReservation quota
    ) {
    }

    /**
     * Issues a new OTP challenge, invalidating previous active challenges of the same email+purpose.
     * Commits the DB reservation and challenge BEFORE dispatching email on the OTP executor so no DB
     * transaction or row locks are held over network I/O, and bounds HTTP wait time to prevent frontend
     * timeouts when SMTP is slow. Compensates DB state if delivery fails either fast or asynchronously.
     */
    public OtpChallengeResponse issueChallenge(
            String normalizedEmail,
            OtpPurpose purpose,
            String pendingName,
            String pendingPasswordHash,
            String recipientDisplayName,
            String clientIp
    ) {
        ipRateLimiter.checkAndRecord(clientIp);
        otpEmailSender.validateConfiguration();

        // Ensure quota row exists outside the locking transaction to avoid InnoDB gap-lock deadlocks.
        LocalDate quotaDate = otpQuotaService.ensureTodayQuotaRow(normalizedEmail);

        PreparedChallenge prepared = transactionTemplate.execute(status -> {
            Instant now = Instant.now(clock);
            var lockedQuota = otpQuotaService.lockQuotaRow(normalizedEmail, quotaDate);

            Optional<EmailOtpChallenge> activeExisting = challengeRepository
                    .findTopByEmailAndPurposeAndConsumedFalseAndInvalidatedFalseOrderByCreatedAtDesc(
                            normalizedEmail,
                            purpose
                    );
            activeExisting.ifPresent(existing -> enforceCooldown(existing, now));

            OtpQuotaService.QuotaReservation quota = otpQuotaService.incrementLockedQuota(lockedQuota);
            challengeRepository.invalidateActiveChallenges(normalizedEmail, purpose, now);

            UUID challengeId = UUID.randomUUID();
            String rawOtp = generateSixDigitOtp();

            EmailOtpChallenge challenge = new EmailOtpChallenge();
            challenge.setId(challengeId);
            challenge.setEmail(normalizedEmail);
            challenge.setPurpose(purpose);
            challenge.setOtpHash(hashOtp(challengeId, normalizedEmail, purpose, rawOtp));
            challenge.setPendingName(pendingName);
            challenge.setPendingPasswordHash(pendingPasswordHash);
            challenge.setExpiresAt(now.plusSeconds(expirySeconds));
            challenge.setLastSentAt(now);
            challenge.setAttemptCount(0);
            challenge.setMaxAttempts(maxVerifyAttempts);
            challenge.setConsumed(false);
            challenge.setInvalidated(false);
            challenge.setClientIp(truncateIp(clientIp));

            challengeRepository.saveAndFlush(challenge);
            return new PreparedChallenge(challengeId, rawOtp, quota);
        });

        if (prepared == null) {
            throw new IllegalStateException("Failed to prepare OTP verification challenge");
        }

        boolean queuedInBackground = dispatchOtpEmailBounded(
                prepared,
                normalizedEmail,
                recipientDisplayName,
                purpose
        );

        String message = switch (purpose) {
            case REGISTER -> "Verification code sent to " + normalizedEmail + ". Enter the 6-digit code to create your account.";
            case PASSWORD_RESET -> "If an account exists for this email address, a verification code has been sent.";
        };

        return new OtpChallengeResponse(
                prepared.challengeId(),
                normalizedEmail,
                purpose,
                expirySeconds,
                resendCooldownSeconds,
                prepared.quota().dailyLimit(),
                prepared.quota().sentCount(),
                prepared.quota().remainingQuota(),
                message
        );
    }

    /**
     * Records an IP rate-limit check and produces a generic challenge response without sending an email
     * (used to prevent account enumeration during password recovery for unregistered addresses).
     */
    public OtpChallengeResponse createGenericNonEnumeratingResponse(
            String normalizedEmail,
            OtpPurpose purpose,
            String clientIp,
            String message
    ) {
        ipRateLimiter.checkAndRecord(clientIp);
        int dailyLimit = otpQuotaService.getDailyLimitPerEmail();
        return new OtpChallengeResponse(
                UUID.randomUUID(),
                normalizedEmail,
                purpose,
                expirySeconds,
                resendCooldownSeconds,
                dailyLimit,
                0,
                dailyLimit,
                message
        );
    }

    @Transactional
    public void invalidateActiveChallenges(String normalizedEmail, OtpPurpose purpose) {
        challengeRepository.invalidateActiveChallenges(normalizedEmail, purpose, Instant.now(clock));
    }

    /**
     * Dispatches the OTP email on otpEmailExecutor and waits at most syncDispatchWaitMs.
     * Returns true when SMTP is still completing asynchronously in the background.
     */
    private boolean dispatchOtpEmailBounded(
            PreparedChallenge prepared,
            String normalizedEmail,
            String recipientDisplayName,
            OtpPurpose purpose
    ) {
        long expiryMinutes = Math.max(1L, (expirySeconds + 59L) / 60L);
        AtomicBoolean compensated = new AtomicBoolean(false);

        CompletableFuture<Void> dispatchFuture;
        try {
            dispatchFuture = CompletableFuture.runAsync(() -> {
                try {
                    otpEmailSender.sendOtpEmail(
                            normalizedEmail,
                            recipientDisplayName,
                            prepared.rawOtp(),
                            purpose,
                            expiryMinutes
                    );
                } catch (RuntimeException | Error failure) {
                    compensateOnce(
                            compensated,
                            prepared.challengeId(),
                            normalizedEmail,
                            prepared.quota().quotaDate()
                    );
                    throw failure;
                }
            }, otpEmailExecutor);
        } catch (TaskRejectedException ex) {
            compensateOnce(compensated, prepared.challengeId(), normalizedEmail, prepared.quota().quotaDate());
            throw new ExternalServiceException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Email delivery service is temporarily busy. Please try again shortly."
            );
        }

        if (syncDispatchWaitMs <= 0) {
            return true;
        }

        try {
            dispatchFuture.get(syncDispatchWaitMs, TimeUnit.MILLISECONDS);
            return false;
        } catch (TimeoutException ex) {
            log.info(
                    "OTP email dispatch continuing asynchronously after {}ms for challengeId={} purpose={}",
                    syncDispatchWaitMs,
                    prepared.challengeId(),
                    purpose
            );
            return true;
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof RuntimeException runtimeEx) {
                throw runtimeEx;
            }
            throw new ExternalServiceException(
                    HttpStatus.BAD_GATEWAY,
                    "Unable to deliver verification email right now. Please try again shortly."
            );
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return true;
        }
    }

    private void compensateOnce(
            AtomicBoolean compensated,
            UUID challengeId,
            String normalizedEmail,
            LocalDate quotaDate
    ) {
        if (compensated.compareAndSet(false, true)) {
            compensateFailedDelivery(challengeId, normalizedEmail, quotaDate);
        }
    }

    private void compensateFailedDelivery(UUID challengeId, String normalizedEmail, LocalDate quotaDate) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                challengeRepository.findById(challengeId).ifPresent(challenge -> {
                    if (!challenge.isConsumed() && !challenge.isInvalidated()) {
                        challenge.setInvalidated(true);
                        challengeRepository.saveAndFlush(challenge);
                    }
                });
                otpQuotaService.releaseReservedSlot(normalizedEmail, quotaDate);
            });
        } catch (RuntimeException ex) {
            log.warn("Failed to compensate OTP state after email delivery failure for challengeId={}", challengeId, ex);
        }
    }

    /**
     * Issues a fresh OTP for an existing unconsumed challenge while enforcing the 60s cooldown
     * and shared 5/day UTC quota without resetting the daily counter.
     */
    public OtpChallengeResponse resendChallenge(
            UUID challengeId,
            String normalizedEmail,
            OtpPurpose purpose,
            String recipientDisplayName,
            String clientIp
    ) {
        EmailOtpChallenge previous = challengeRepository
                .findByIdAndEmailAndPurpose(challengeId, normalizedEmail, purpose)
                .orElseThrow(() -> new BadRequestException("Verification session not found. Please start again."));

        if (previous.isConsumed()) {
            throw new BadRequestException("This verification code has already been used.");
        }

        if (purpose == OtpPurpose.REGISTER &&
                (previous.getPendingName() == null || previous.getPendingPasswordHash() == null)) {
            throw new BadRequestException("Registration session expired. Please submit your details again.");
        }

        enforceCooldownTimestamp(previous.getLastSentAt(), Instant.now(clock));

        String displayName = recipientDisplayName != null
                ? recipientDisplayName
                : previous.getPendingName();

        return issueChallenge(
                normalizedEmail,
                purpose,
                previous.getPendingName(),
                previous.getPendingPasswordHash(),
                displayName,
                clientIp
        );
    }

    /**
     * Verifies an OTP challenge in constant time, enforcing expiry, single-use,
     * and maximum 5 verification attempts. Persists attempt counts even on failure.
     */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public EmailOtpChallenge verifyAndConsume(
            UUID challengeId,
            String normalizedEmail,
            OtpPurpose purpose,
            String rawOtp,
            String clientIp
    ) {
        ipRateLimiter.checkAndRecord(clientIp);

        EmailOtpChallenge challenge = challengeRepository
                .findByIdAndEmailAndPurpose(challengeId, normalizedEmail, purpose)
                .orElseThrow(() -> new UnauthorizedException("Invalid or expired verification session"));

        if (challenge.isConsumed()) {
            throw new UnauthorizedException("This verification code has already been used. Request a new code.");
        }

        if (challenge.isInvalidated()) {
            throw new UnauthorizedException("This verification code is no longer valid. Request a new code.");
        }

        Instant now = Instant.now(clock);
        if (now.isAfter(challenge.getExpiresAt())) {
            challenge.setInvalidated(true);
            challengeRepository.saveAndFlush(challenge);
            throw new UnauthorizedException("Verification code has expired. Please request a new code.");
        }

        if (challenge.getAttemptCount() >= challenge.getMaxAttempts()) {
            challenge.setInvalidated(true);
            challengeRepository.saveAndFlush(challenge);
            throw new UnauthorizedException("Maximum verification attempts exceeded. Please request a new code.");
        }

        String candidateHash = hashOtp(challenge.getId(), normalizedEmail, purpose, rawOtp);
        boolean matched = MessageDigest.isEqual(
                candidateHash.getBytes(StandardCharsets.UTF_8),
                challenge.getOtpHash().getBytes(StandardCharsets.UTF_8)
        );

        if (!matched) {
            int nextAttempts = challenge.getAttemptCount() + 1;
            challenge.setAttemptCount(nextAttempts);
            int remaining = Math.max(0, challenge.getMaxAttempts() - nextAttempts);
            if (remaining == 0) {
                challenge.setInvalidated(true);
            }
            challengeRepository.saveAndFlush(challenge);

            if (remaining == 0) {
                throw new UnauthorizedException(
                        "Incorrect verification code. Maximum attempts reached; please request a new code."
                );
            }
            throw new UnauthorizedException(
                    "Incorrect verification code. " + remaining + " attempt"
                            + (remaining == 1 ? "" : "s") + " remaining."
            );
        }

        challenge.setConsumed(true);
        return challengeRepository.saveAndFlush(challenge);
    }

    private void enforceCooldown(EmailOtpChallenge existing, Instant now) {
        if (existing.isConsumed() || existing.isInvalidated()) {
            return;
        }
        enforceCooldownTimestamp(existing.getLastSentAt(), now);
    }

    private void enforceCooldownTimestamp(Instant lastSentAt, Instant now) {
        if (lastSentAt == null) {
            return;
        }
        long elapsedSeconds = Math.max(0L, Duration.between(lastSentAt, now).getSeconds());
        if (elapsedSeconds < resendCooldownSeconds) {
            long waitSeconds = resendCooldownSeconds - elapsedSeconds;
            throw new TooManyRequestsException(
                    "Please wait " + waitSeconds + " second" + (waitSeconds == 1 ? "" : "s")
                            + " before requesting another verification code."
            );
        }
    }

    private static String generateSixDigitOtp() {
        int code = SECURE_RANDOM.nextInt(1_000_000);
        return String.format("%06d", code);
    }

    private static String hashOtp(UUID challengeId, String email, OtpPurpose purpose, String rawOtp) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String material = challengeId + ":" + email + ":" + purpose.name() + ":" + rawOtp;
            byte[] hashed = digest.digest(material.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", ex);
        }
    }

    private static String truncateIp(String clientIp) {
        if (clientIp == null) return null;
        String trimmed = clientIp.trim();
        return trimmed.length() <= 64 ? trimmed : trimmed.substring(0, 64);
    }
}
