package com.codeatlas.ai;

import com.codeatlas.entity.AiProviderId;
import com.codeatlas.exception.BadRequestException;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Central registry mapping AiProviderId enums to their concrete provider adapters.
 */
@Component
public class AiProviderRegistry {

    private final Map<AiProviderId, AiProvider> providers = new EnumMap<>(AiProviderId.class);

    public AiProviderRegistry(List<AiProvider> providerList) {
        for (AiProvider provider : providerList) {
            providers.put(provider.getProviderId(), provider);
        }
    }

    public AiProvider getRequired(AiProviderId providerId) {
        AiProvider provider = providers.get(providerId);
        if (provider == null) {
            throw new BadRequestException("Unsupported AI provider: " + providerId);
        }
        return provider;
    }

    public Collection<AiProvider> getAll() {
        return List.of(
                getRequired(AiProviderId.GEMINI),
                getRequired(AiProviderId.OPENAI),
                getRequired(AiProviderId.GROQ),
                getRequired(AiProviderId.CUSTOM_OPENAI_COMPATIBLE)
        );
    }
}
