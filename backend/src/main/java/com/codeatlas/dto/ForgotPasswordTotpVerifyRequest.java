package com.codeatlas.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import java.util.Locale;

/**
 * Request payload to verify password recovery using a 6-digit Google Authenticator code
 * or a single-use backup recovery code.
 */
public record ForgotPasswordTotpVerifyRequest(
        @NotBlank(message = "Email address is required")
        @Email(message = "Enter a valid email address")
        String email,

        @NotBlank(message = "Authenticator or recovery code is required")
        String code
) {
    public ForgotPasswordTotpVerifyRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
        code = code == null ? null : code.trim();
    }
}
