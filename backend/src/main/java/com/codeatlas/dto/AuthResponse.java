package com.codeatlas.dto;

/**
 * Authentication response containing a short-lived JWT access token and user profile.
 */
public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        UserResponse user
) {
}
