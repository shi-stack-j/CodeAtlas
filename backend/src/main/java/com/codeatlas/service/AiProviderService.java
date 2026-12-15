package com.codeatlas.service;

import com.codeatlas.ai.AiProviderRegistry;
import com.codeatlas.dto.AiProviderInfoResponse;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Exposes supported AI provider capabilities and model presets.
 */
@Service
public class AiProviderService {

    private final AiProviderRegistry providerRegistry;

    public AiProviderService(AiProviderRegistry providerRegistry) {
        this.providerRegistry = providerRegistry;
    }

    public List<AiProviderInfoResponse> listSupportedProviders() {
        return providerRegistry.getAll().stream()
                .map(AiProviderInfoResponse::from)
                .toList();
    }
}
