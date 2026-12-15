package com.codeatlas.dto;

import com.codeatlas.entity.OtpPurpose;

import java.util.UUID;

/**
 * Response returned when an authentication OTP challenge has been issued or resent.
 */
public record OtpChallengeResponse(
        UUID challengeId,
        String email,
        OtpPurpose purpose,
        long expiresInSeconds,
        long resendAvailableInSeconds,
        int dailyLimit,
        int dailySentCount,
        int remainingDailyQuota,
        String message
) {
}
