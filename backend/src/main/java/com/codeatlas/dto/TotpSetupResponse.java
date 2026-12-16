package com.codeatlas.dto;

/**
 * Setup payload containing the QR code image data URI and manual Base32 setup key.
 * Returned only during active setup/replacement and never persisted in logs.
 */
public record TotpSetupResponse(
        String qrCodeDataUri,
        String manualEntryKey,
        String issuer,
        String message
) {
}
