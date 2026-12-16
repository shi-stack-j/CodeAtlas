package com.codeatlas.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.Locale;
import java.util.UUID;

/**
 * Request payload to verify the initial 6-digit Google Authenticator code and activate an account.
 */
public record VerifyTotpRegistrationRequest(
        @NotNull(message = "Registration challenge ID is required")
        UUID challengeId,

        @NotBlank(message = "Email address is required")
        @Email(message = "Enter a valid email address")
        String email,

        @NotBlank(message = "6-digit authenticator code is required")
        @Pattern(regexp = "^\\d{6}$", message = "Enter a valid 6-digit authenticator code")
        String code
) {
    public VerifyTotpRegistrationRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
        code = code == null ? null : code.trim();
    }
}
