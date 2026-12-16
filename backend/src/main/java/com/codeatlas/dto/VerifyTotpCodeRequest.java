package com.codeatlas.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Request payload containing a 6-digit Google Authenticator verification code.
 */
public record VerifyTotpCodeRequest(
        @NotBlank(message = "6-digit authenticator code is required")
        @Pattern(regexp = "^\\d{6}$", message = "Enter a valid 6-digit authenticator code")
        String code
) {
    public VerifyTotpCodeRequest {
        code = code == null ? null : code.trim();
    }
}
