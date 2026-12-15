package com.codeatlas.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body to rename an existing AI conversation.
 */
public record RenameConversationRequest(
        @NotBlank(message = "Conversation title is required")
        @Size(max = 200, message = "Conversation title must not exceed 200 characters")
        String title
) {
}
