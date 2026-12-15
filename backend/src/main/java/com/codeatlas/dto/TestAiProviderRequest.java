package com.codeatlas.dto;

import com.codeatlas.entity.AiProviderId;
import com.codeatlas.entity.CredentialMode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request payload for testing connectivity to an AI provider.
 */
public record TestAiProviderRequest(
        UUID configurationId,

        @NotNull(message = "Provider ID is required")
        AiProviderId providerId,

        @NotBlank(message = "Model ID is required")
        @Size(max = 150, message = "Model ID is too long")
        String selectedModelId,

        @NotNull(message = "Credential storage mode is required")
        CredentialMode credentialMode,

        @Size(max = 500, message = "API key exceeds maximum allowed length")
        String apiKey,

        @Size(max = 500, message = "Custom base URL is too long")
        String customBaseUrl
) {
    public TestAiProviderRequest {
        selectedModelId = selectedModelId == null ? null : selectedModelId.trim();
        apiKey = apiKey == null ? null : apiKey.trim();
        customBaseUrl = customBaseUrl == null ? null : customBaseUrl.trim();
    }
}
