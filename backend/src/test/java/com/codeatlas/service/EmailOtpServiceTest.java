package com.codeatlas.service;

import com.codeatlas.dto.OtpChallengeResponse;
import com.codeatlas.entity.EmailOtpChallenge;
import com.codeatlas.entity.EmailOtpDailyQuota;
import com.codeatlas.entity.OtpPurpose;
import com.codeatlas.exception.ExternalServiceException;
import com.codeatlas.exception.TooManyRequestsException;
import com.codeatlas.exception.UnauthorizedException;
import com.codeatlas.repository.EmailOtpChallengeRepository;
import com.codeatlas.repository.EmailOtpDailyQuotaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class EmailOtpServiceTest {

    @Autowired
    private EmailOtpChallengeRepository challengeRepository;

    @Autowired
    private EmailOtpDailyQuotaRepository quotaRepository;

    @Autowired
    private OtpQuotaRowInitializer rowInitializer;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private MutableClock clock;

    @BeforeEach
    void clean() {
        challengeRepository.deleteAll();
        quotaRepository.deleteAll();
        clock = new MutableClock(Instant.parse("2026-12-15T23:55:00Z"));
    }

    private EmailOtpService buildService(OtpEmailSender sender, long syncWaitMs, int dailyLimit) {
        OtpQuotaService quotaService = new OtpQuotaService(quotaRepository, rowInitializer, dailyLimit, clock);
        return new EmailOtpService(
                challengeRepository,
                quotaService,
                sender,
                new OtpIpRateLimiter(100, 900),
                new TransactionTemplate(transactionManager),
                Executors.newFixedThreadPool(4),
                300,
                60,
                5,
                syncWaitMs,
                clock
        );
    }

    @Test
    void slowSmtpDeliveryReturnsWithinBoundedWaitAndCompletesAsynchronously() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicReference<String> deliveredOtp = new AtomicReference<>();

        OtpEmailSender slowSender = (email, name, otp, purpose, mins) -> {
            started.countDown();
            try {
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            deliveredOtp.set(otp);
        };

        EmailOtpService service = buildService(slowSender, 100, 5);
        long startNs = System.nanoTime();
        OtpChallengeResponse response = service.issueChallenge(
                "slow.user@gmail.com",
                OtpPurpose.REGISTER,
                "Slow User",
                "hashed-pw",
                "Slow User",
                "127.0.0.1"
        );
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;

        assertThat(elapsedMs).isLessThan(1000L);
        assertThat(response.challengeId()).isNotNull();
        assertThat(started.await(2, TimeUnit.SECONDS)).isTrue();

        release.countDown();
        for (int i = 0; i < 40 && deliveredOtp.get() == null; i++) {
            Thread.sleep(25);
        }
        assertThat(deliveredOtp.get()).matches("^\\d{6}$");

        EmailOtpChallenge verified = service.verifyAndConsume(
                response.challengeId(),
                "slow.user@gmail.com",
                OtpPurpose.REGISTER,
                deliveredOtp.get(),
                "127.0.0.1"
        );
        assertThat(verified.isConsumed()).isTrue();
    }

    @Test
    void asyncDeliveryFailureAfterBoundedWaitInvalidatesChallengeAndReleasesQuota() throws Exception {
        CountDownLatch allowFailure = new CountDownLatch(1);
        CountDownLatch compensatedSignal = new CountDownLatch(1);

        OtpEmailSender failingSlowSender = (email, name, otp, purpose, mins) -> {
            try {
                allowFailure.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            try {
                throw new ExternalServiceException(HttpStatus.BAD_GATEWAY, "SMTP timeout");
            } finally {
                compensatedSignal.countDown();
            }
        };

        EmailOtpService service = buildService(failingSlowSender, 80, 5);
        OtpChallengeResponse response = service.issueChallenge(
                "async.fail@gmail.com",
                OtpPurpose.REGISTER,
                "Async Fail",
                "hashed-pw",
                "Async Fail",
                "127.0.0.1"
        );

        allowFailure.countDown();
        assertThat(compensatedSignal.await(2, TimeUnit.SECONDS)).isTrue();

        EmailOtpChallenge stored = null;
        for (int i = 0; i < 40; i++) {
            stored = challengeRepository.findById(response.challengeId()).orElseThrow();
            if (stored.isInvalidated()) {
                break;
            }
            Thread.sleep(25);
        }

        assertThat(stored).isNotNull();
        assertThat(stored.isInvalidated()).isTrue();

        EmailOtpDailyQuota quota = quotaRepository
                .findByEmailAndUtcDate("async.fail@gmail.com", LocalDate.of(2026, 12, 15))
                .orElseThrow();
        assertThat(quota.getSentCount()).isZero();
    }

    @Test
    void utcDayBoundaryResetsDailyQuotaAndEnforcesExactFiveMinuteExpiry() {
        AtomicReference<String> lastOtp = new AtomicReference<>();
        OtpEmailSender recordingSender = (email, name, otp, purpose, mins) -> lastOtp.set(otp);
        EmailOtpService service = buildService(recordingSender, 2000, 5);

        // Exhaust 5/day on 2026-12-15 UTC (starting at 23:50:00Z so all 5 stay in the same UTC day)
        clock.setInstant(Instant.parse("2026-12-15T23:50:00Z"));
        OtpChallengeResponse latestChallenge = null;
        for (int i = 0; i < 5; i++) {
            latestChallenge = service.issueChallenge(
                    "utc.boundary@gmail.com",
                    OtpPurpose.PASSWORD_RESET,
                    null,
                    null,
                    "UTC User",
                    "127.0.0.1"
            );
            clock.advanceSeconds(65);
        }

        assertThatThrownBy(() -> service.issueChallenge(
                "utc.boundary@gmail.com",
                OtpPurpose.PASSWORD_RESET,
                null,
                null,
                "UTC User",
                "127.0.0.1"
        )).isInstanceOf(TooManyRequestsException.class);

        // Advance past 300s expiry of the 5th challenge and past 00:00:00Z UTC
        clock.advanceSeconds(301);
        UUID expiredChallengeId = latestChallenge.challengeId();
        String expiredOtp = lastOtp.get();
        assertThatThrownBy(() -> service.verifyAndConsume(
                expiredChallengeId,
                "utc.boundary@gmail.com",
                OtpPurpose.PASSWORD_RESET,
                expiredOtp,
                "127.0.0.1"
        )).isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("expired");

        // Next UTC day (2026-12-16) grants fresh 5-email quota
        OtpChallengeResponse nextDay = service.issueChallenge(
                "utc.boundary@gmail.com",
                OtpPurpose.PASSWORD_RESET,
                null,
                null,
                "UTC User",
                "127.0.0.1"
        );
        assertThat(nextDay.dailySentCount()).isEqualTo(1);
        assertThat(nextDay.remainingDailyQuota()).isEqualTo(4);
    }

    @Test
    void concurrentRequestsDoNotCorruptQuotaOrLeaveDuplicateActiveChallenges() throws Exception {
        OtpEmailSender noopSender = (email, name, otp, purpose, mins) -> {};
        EmailOtpService service = buildService(noopSender, 2000, 5);

        int threads = 6;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                ready.countDown();
                go.await(5, TimeUnit.SECONDS);
                try {
                    service.issueChallenge(
                            "concurrent@gmail.com",
                            OtpPurpose.REGISTER,
                            "Concurrent",
                            "hashed-pw",
                            "Concurrent",
                            "127.0.0.1"
                    );
                    return true;
                } catch (TooManyRequestsException ex) {
                    return false;
                }
            });
        }

        List<Future<Boolean>> futures = new ArrayList<>();
        for (Callable<Boolean> task : tasks) {
            futures.add(pool.submit(task));
        }
        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        go.countDown();

        int successes = 0;
        for (Future<Boolean> f : futures) {
            if (Boolean.TRUE.equals(f.get(10, TimeUnit.SECONDS))) {
                successes++;
            }
        }
        pool.shutdownNow();

        // Only 1 request may succeed within the 60s cooldown window
        assertThat(successes).isEqualTo(1);

        EmailOtpDailyQuota quota = quotaRepository
                .findByEmailAndUtcDate("concurrent@gmail.com", LocalDate.of(2026, 12, 15))
                .orElseThrow();
        assertThat(quota.getSentCount()).isEqualTo(1);

        long activeCount = challengeRepository.findAll().stream()
                .filter(c -> "concurrent@gmail.com".equals(c.getEmail()) && !c.isConsumed() && !c.isInvalidated())
                .count();
        assertThat(activeCount).isEqualTo(1);
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        void setInstant(Instant instant) {
            this.current = instant;
        }

        void advanceSeconds(long seconds) {
            this.current = this.current.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
