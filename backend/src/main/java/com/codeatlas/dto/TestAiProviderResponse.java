package com.codeatlas.dto;

import java.time.Instant;

/**
 * Connectivity test outcome returned to the frontend without echoing credentials.
 */
public record TestAiProviderResponse(
        boolean success,
        String connectionStatus,
        String code,
        String message,
        Instant testedAt
) {
}
