package com.codeatlas.dto;

import java.util.UUID;

/**
 * Response returned when initiating Google Authenticator registration before account activation.
 */
public record TotpRegistrationChallengeResponse(
        UUID challengeId,
        String email,
        String qrCodeDataUri,
        String manualEntryKey,
        String issuer,
        long expiresInSeconds,
        String message
) {
}
