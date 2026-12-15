package com.codeatlas.dto;

import com.codeatlas.ai.AiProvider;

import java.util.List;

/**
 * Public metadata describing a supported AI provider and its suggested models.
 */
public record AiProviderInfoResponse(
        String id,
        String displayName,
        String description,
        boolean requiresCustomBaseUrl,
        String defaultBaseUrl,
        List<AiProvider.AiModelOption> suggestedModels
) {
    public static AiProviderInfoResponse from(AiProvider provider) {
        return new AiProviderInfoResponse(
                provider.getProviderId().name(),
                provider.getDisplayName(),
                provider.getDescription(),
                provider.requiresCustomBaseUrl(),
                provider.getDefaultBaseUrl(),
                provider.getSuggestedModels()
        );
    }
}
