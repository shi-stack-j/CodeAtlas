package com.codeatlas.dto;

import java.time.Instant;

/**
 * Standard health check payload returned by {@code GET /api/v1/health}.
 */
public record HealthResponse(
        String status,
        String service,
        String version,
        String phase,
        Instant timestamp
) {
}
