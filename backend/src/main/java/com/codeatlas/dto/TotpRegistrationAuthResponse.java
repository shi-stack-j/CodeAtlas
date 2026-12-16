package com.codeatlas.dto;

import java.util.List;

/**
 * Authentication response returned once Google Authenticator registration completes,
 * including the one-time backup recovery codes displayed once to the user.
 */
public record TotpRegistrationAuthResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        UserResponse user,
        List<String> recoveryCodes
) {
}
