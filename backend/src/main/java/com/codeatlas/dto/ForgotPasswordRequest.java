package com.codeatlas.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import java.util.Locale;

/**
 * Request payload to initiate email-OTP password recovery.
 */
public record ForgotPasswordRequest(
        @NotBlank(message = "Email address is required")
        @Email(message = "Enter a valid email address")
        String email
) {
    public ForgotPasswordRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
