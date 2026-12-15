package com.codeatlas.dto;

import com.codeatlas.entity.AnalysisStatus;
import com.codeatlas.entity.RepositoryStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Summary of an authenticated user's connected repository available for AI chat context.
 */
public record AiRepositorySummaryResponse(
        UUID id,
        String name,
        String fullName,
        String primaryLanguage,
        String defaultBranch,
        RepositoryStatus status,
        int fileCount,
        AnalysisStatus analysisStatus,
        Instant lastSynchronizedAt
) {
}
