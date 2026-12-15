package com.codeatlas.service;

import com.codeatlas.entity.OtpPurpose;

/**
 * Abstraction for delivering transactional authentication OTP emails.
 */
public interface OtpEmailSender {

    /**
     * Validates that outbound email delivery is ready before persisting OTP challenges.
     */
    default void validateConfiguration() {
    }

    void sendOtpEmail(
            String recipientEmail,
            String recipientName,
            String otpCode,
            OtpPurpose purpose,
            long expiryMinutes
    );
}
