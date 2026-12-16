package com.codeatlas.dto;

import java.util.List;

/**
 * Response returned when Google Authenticator is activated or replaced,
 * containing newly generated one-time recovery codes displayed once.
 */
public record TotpActivationResponse(
        boolean enabled,
        List<String> recoveryCodes,
        String message
) {
}
