package com.codeatlas.dto;

/**
 * Synchronous chat response containing both the persisted user prompt,
 * assistant reply (or failed status record), and updated conversation summary.
 */
public record SendMessageResponse(
        AiConversationResponse conversation,
        AiMessageResponse userMessage,
        AiMessageResponse assistantMessage
) {
}
