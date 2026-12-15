package com.codeatlas.service;

import com.codeatlas.exception.TooManyRequestsException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sliding-window per-IP rate limiter protecting OTP send and verification endpoints against abuse.
 */
@Component
public class OtpIpRateLimiter {

    private final int maxRequestsPerWindow;
    private final long windowSeconds;
    private final Map<String, Deque<Instant>> buckets = new ConcurrentHashMap<>();

    public OtpIpRateLimiter(
            @Value("${app.otp.ip-max-requests-per-window:25}") int maxRequestsPerWindow,
            @Value("${app.otp.ip-window-seconds:900}") long windowSeconds
    ) {
        this.maxRequestsPerWindow = Math.max(1, maxRequestsPerWindow);
        this.windowSeconds = Math.max(10L, windowSeconds);
    }

    public void checkAndRecord(String clientIp) {
        String key = (clientIp == null || clientIp.isBlank()) ? "unknown" : clientIp.trim();
        Instant now = Instant.now();
        Instant cutoff = now.minusSeconds(windowSeconds);

        Deque<Instant> timestamps = buckets.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequestsPerWindow) {
                throw new TooManyRequestsException(
                        "Too many verification requests from this network address. Please wait a few minutes before retrying."
                );
            }
            timestamps.addLast(now);
        }

        if (buckets.size() > 2048) {
            cleanupExpired(cutoff);
        }
    }

    private void cleanupExpired(Instant cutoff) {
        buckets.entrySet().removeIf(entry -> {
            Deque<Instant> deque = entry.getValue();
            synchronized (deque) {
                while (!deque.isEmpty() && deque.peekFirst().isBefore(cutoff)) {
                    deque.pollFirst();
                }
                return deque.isEmpty();
            }
        });
    }
}
