package com.codeatlas.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.Locale;
import java.util.UUID;

/**
 * Request payload to verify a 6-digit email OTP code.
 */
public record VerifyOtpRequest(
        @NotNull(message = "Verification challenge ID is required")
        UUID challengeId,

        @NotBlank(message = "Email address is required")
        @Email(message = "Enter a valid email address")
        String email,

        @NotBlank(message = "6-digit verification code is required")
        @Pattern(regexp = "^\\d{6}$", message = "Enter a valid 6-digit verification code")
        String otp
) {
    public VerifyOtpRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
        otp = otp == null ? null : otp.trim();
    }
}
