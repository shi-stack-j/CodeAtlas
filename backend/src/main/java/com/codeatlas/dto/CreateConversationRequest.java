package com.codeatlas.dto;

import com.codeatlas.entity.AiProviderId;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request body to create a new persistent AI conversation.
 * Can optionally attach a user-owned repository for RAG-grounded Q&A.
 */
public record CreateConversationRequest(
        UUID configurationId,
        AiProviderId providerId,
        UUID repositoryId,
        @Size(max = 200, message = "Conversation title must not exceed 200 characters")
        String title
) {
}
