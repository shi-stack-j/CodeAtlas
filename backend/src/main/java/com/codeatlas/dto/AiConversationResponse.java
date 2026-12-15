package com.codeatlas.dto;

import com.codeatlas.entity.AiProviderId;

import java.time.Instant;
import java.util.UUID;

/**
 * Safe representation of an AI conversation owned by the authenticated user.
 */
public record AiConversationResponse(
        UUID id,
        UUID configurationId,
        UUID repositoryId,
        String repositoryFullName,
        AiProviderId providerId,
        String modelId,
        String title,
        int messageCount,
        Instant createdAt,
        Instant updatedAt,
        Instant lastMessageAt
) {
}
