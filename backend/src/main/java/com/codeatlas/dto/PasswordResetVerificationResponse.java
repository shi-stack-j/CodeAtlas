package com.codeatlas.dto;

/**
 * Response returned after PASSWORD_RESET OTP verification containing a short-lived,
 * single-use reset token (never a login JWT).
 */
public record PasswordResetVerificationResponse(
        String resetToken,
        long expiresInSeconds,
        String message
) {
}
