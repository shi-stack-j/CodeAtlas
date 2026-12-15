package com.codeatlas.dto;

import com.codeatlas.entity.AiProviderId;
import com.codeatlas.entity.DocumentationCategory;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Persisted repository documentation response returned safely to the frontend.
 */
public record RepositoryDocumentResponse(
        UUID id,
        UUID repositoryId,
        DocumentationCategory category,
        String categoryLabel,
        String title,
        String content,
        AiProviderId providerId,
        String modelId,
        UUID analysisRunId,
        List<AiSourceCitation> citations,
        int version,
        Instant createdAt,
        Instant updatedAt
) {
}
