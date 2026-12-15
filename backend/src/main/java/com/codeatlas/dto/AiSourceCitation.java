package com.codeatlas.dto;

import java.util.UUID;

/**
 * Verified source reference retrieved from a connected repository and supplied to the AI.
 * Line numbers are strictly 1-based positions from stored source content when available.
 */
public record AiSourceCitation(
        UUID repositoryId,
        UUID fileId,
        String filePath,
        String fileName,
        String symbolName,
        String symbolType,
        Integer startLine,
        Integer endLine,
        String matchReason
) {
}
