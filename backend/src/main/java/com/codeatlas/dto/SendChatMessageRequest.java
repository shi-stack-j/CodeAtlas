package com.codeatlas.dto;

import com.codeatlas.entity.AiProviderId;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request body to send a user prompt into an AI conversation.
 * Optional configurationId/providerId/repositoryId overrides settings for this turn.
 * sessionApiKey is accepted strictly in memory for SESSION_ONLY providers and never persisted.
 */
public record SendChatMessageRequest(
        @NotBlank(message = "Message content is required")
        @Size(max = 16000, message = "Message content must not exceed 16000 characters")
        String content,
        UUID configurationId,
        AiProviderId providerId,
        UUID repositoryId,
        @Size(max = 500, message = "API key length is invalid")
        String sessionApiKey
) {
}
