package com.codeatlas.dto;

import com.codeatlas.entity.OtpPurpose;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.Locale;
import java.util.UUID;

/**
 * Request payload to resend an email OTP verification code.
 */
public record ResendOtpRequest(
        @NotNull(message = "Verification challenge ID is required")
        UUID challengeId,

        @NotBlank(message = "Email address is required")
        @Email(message = "Enter a valid email address")
        String email,

        @NotNull(message = "OTP purpose is required")
        OtpPurpose purpose
) {
    public ResendOtpRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
