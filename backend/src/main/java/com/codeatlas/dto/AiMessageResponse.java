package com.codeatlas.dto;

import com.codeatlas.entity.AiMessageRole;
import com.codeatlas.entity.AiMessageStatus;
import com.codeatlas.entity.AiProviderId;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Safe representation of a single message inside an AI conversation,
 * including verified retrieved source citations when grounded in a repository.
 */
public record AiMessageResponse(
        UUID id,
        UUID conversationId,
        AiMessageRole role,
        String content,
        AiProviderId providerId,
        String modelId,
        AiMessageStatus status,
        String errorMessage,
        UUID repositoryId,
        List<AiSourceCitation> citations,
        Instant createdAt
) {
}
