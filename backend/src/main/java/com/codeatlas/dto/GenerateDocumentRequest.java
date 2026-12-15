package com.codeatlas.dto;

import com.codeatlas.entity.AiProviderId;
import com.codeatlas.entity.DocumentationCategory;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request payload to generate or regenerate documentation for one category of a repository.
 */
public record GenerateDocumentRequest(
        @NotNull(message = "Documentation category is required")
        DocumentationCategory category,
        UUID configurationId,
        AiProviderId providerId,
        @Size(max = 500, message = "API key length is invalid")
        String sessionApiKey
) {
}
