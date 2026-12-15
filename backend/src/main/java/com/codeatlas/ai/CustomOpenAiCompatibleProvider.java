package com.codeatlas.ai;

import com.codeatlas.entity.AiProviderId;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@Component
public class CustomOpenAiCompatibleProvider implements AiProvider {

    private final ProviderHttpExecutor httpExecutor;
    private final AiChatHttpExecutor chatHttpExecutor;
    private final CustomEndpointValidator endpointValidator;

    public CustomOpenAiCompatibleProvider(
            ProviderHttpExecutor httpExecutor,
            AiChatHttpExecutor chatHttpExecutor,
            CustomEndpointValidator endpointValidator
    ) {
        this.httpExecutor = httpExecutor;
        this.chatHttpExecutor = chatHttpExecutor;
        this.endpointValidator = endpointValidator;
    }

    @Override
    public AiProviderId getProviderId() {
        return AiProviderId.CUSTOM_OPENAI_COMPATIBLE;
    }

    @Override
    public String getDisplayName() {
        return "Custom OpenAI-Compatible";
    }

    @Override
    public String getDescription() {
        return "Any HTTPS OpenAI-compatible API endpoint (OpenRouter, Together, self-hosted gateway) with custom model ID.";
    }

    @Override
    public boolean requiresCustomBaseUrl() {
        return true;
    }

    @Override
    public String getDefaultBaseUrl() {
        return null;
    }

    @Override
    public List<AiModelOption> getSuggestedModels() {
        return List.of();
    }

    @Override
    public ProviderTestResult testConnection(String apiKey, String modelId, String customBaseUrl) {
        String normalizedBase = endpointValidator.validateAndNormalize(customBaseUrl);
        URI modelsUri = URI.create(normalizedBase + "/models");

        return httpExecutor.probeModelsEndpoint(
                getDisplayName(),
                modelsUri,
                Map.of(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey),
                modelId,
                true,
                false
        );
    }

    @Override
    public GenerationResult generateCompletion(
            String apiKey,
            String modelId,
            String customBaseUrl,
            List<ChatMessageInput> messages
    ) {
        String normalizedBase = endpointValidator.validateAndNormalize(customBaseUrl);
        URI chatUri = URI.create(normalizedBase + "/chat/completions");
        return chatHttpExecutor.generateOpenAiCompatible(getDisplayName(), chatUri, apiKey, modelId, messages);
    }

    @Override
    public void streamCompletion(
            String apiKey,
            String modelId,
            String customBaseUrl,
            List<ChatMessageInput> messages,
            Consumer<String> onDelta,
            Runnable onComplete,
            Consumer<Throwable> onError
    ) {
        String normalizedBase = endpointValidator.validateAndNormalize(customBaseUrl);
        URI chatUri = URI.create(normalizedBase + "/chat/completions");
        chatHttpExecutor.streamOpenAiCompatible(
                getDisplayName(), chatUri, apiKey, modelId, messages, onDelta, onComplete, onError
        );
    }
}
