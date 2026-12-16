package com.codeatlas.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Authenticated request requiring both current password and current authenticator (or recovery) code
 * before disabling, replacing, or regenerating recovery codes.
 */
public record TotpActionAuthRequest(
        @NotBlank(message = "Current password is required")
        String currentPassword,

        @NotBlank(message = "Authenticator or recovery code is required")
        String code
) {
    public TotpActionAuthRequest {
        code = code == null ? null : code.trim();
    }
}
