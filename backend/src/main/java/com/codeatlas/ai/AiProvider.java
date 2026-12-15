package com.codeatlas.ai;

import com.codeatlas.entity.AiProviderId;

import java.util.List;
import java.util.function.Consumer;

/**
 * Provider adapter contract encapsulating endpoint details, authentication headers,
 * suggested models, connectivity verification, and chat text generation / streaming.
 */
public interface AiProvider {

    record AiModelOption(String id, String label) {
    }

    record ProviderTestResult(
            boolean success,
            String code,
            String message
    ) {
    }

    record ChatMessageInput(String role, String content) {
    }

    record GenerationResult(String content, String modelId) {
    }

    AiProviderId getProviderId();

    String getDisplayName();

    String getDescription();

    boolean requiresCustomBaseUrl();

    String getDefaultBaseUrl();

    List<AiModelOption> getSuggestedModels();

    ProviderTestResult testConnection(String apiKey, String modelId, String customBaseUrl);

    GenerationResult generateCompletion(
            String apiKey,
            String modelId,
            String customBaseUrl,
            List<ChatMessageInput> messages
    );

    void streamCompletion(
            String apiKey,
            String modelId,
            String customBaseUrl,
            List<ChatMessageInput> messages,
            Consumer<String> onDelta,
            Runnable onComplete,
            Consumer<Throwable> onError
    );
}
