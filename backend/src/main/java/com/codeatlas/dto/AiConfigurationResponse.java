package com.codeatlas.dto;

import com.codeatlas.entity.AiProviderConfiguration;
import com.codeatlas.entity.CredentialMode;

import java.time.Instant;
import java.util.UUID;

/**
 * Safe AI provider configuration view returned to the owning user.
 * Never exposes plaintext or decrypted API keys.
 */
public record AiConfigurationResponse(
        UUID id,
        String providerId,
        String displayName,
        String selectedModelId,
        String credentialMode,
        String customBaseUrl,
        boolean hasSavedCredential,
        String maskedApiKey,
        String connectionStatus,
        String lastTestMessage,
        Instant lastTestedAt,
        Instant createdAt,
        Instant updatedAt
) {
    public static AiConfigurationResponse from(AiProviderConfiguration config, String displayName) {
        boolean saved = config.getCredentialMode() == CredentialMode.SAVED
                && config.getEncryptedApiKey() != null;

        return new AiConfigurationResponse(
                config.getId(),
                config.getProviderId().name(),
                displayName,
                config.getSelectedModelId(),
                config.getCredentialMode().name(),
                config.getCustomBaseUrl(),
                saved,
                saved ? config.getMaskedApiKey() : null,
                config.getConnectionStatus().name(),
                config.getLastTestMessage(),
                config.getLastTestedAt(),
                config.getCreatedAt(),
                config.getUpdatedAt()
        );
    }
}
