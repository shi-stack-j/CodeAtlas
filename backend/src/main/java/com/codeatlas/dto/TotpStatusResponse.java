package com.codeatlas.dto;

/**
 * Current Google Authenticator status and remaining recovery code count for the authenticated user.
 */
public record TotpStatusResponse(
        boolean enabled,
        long remainingRecoveryCodes
) {
}
