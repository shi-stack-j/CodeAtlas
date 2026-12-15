package com.codeatlas.ai;

import com.codeatlas.entity.AiProviderId;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@Component
public class OpenAiProvider implements AiProvider {

    private static final String BASE_URL = "https://api.openai.com/v1";

    private final ProviderHttpExecutor httpExecutor;
    private final AiChatHttpExecutor chatHttpExecutor;

    public OpenAiProvider(ProviderHttpExecutor httpExecutor, AiChatHttpExecutor chatHttpExecutor) {
        this.httpExecutor = httpExecutor;
        this.chatHttpExecutor = chatHttpExecutor;
    }

    @Override
    public AiProviderId getProviderId() {
        return AiProviderId.OPENAI;
    }

    @Override
    public String getDisplayName() {
        return "OpenAI";
    }

    @Override
    public String getDescription() {
        return "OpenAI platform models authenticated with a user-supplied Bearer API key.";
    }

    @Override
    public boolean requiresCustomBaseUrl() {
        return false;
    }

    @Override
    public String getDefaultBaseUrl() {
        return BASE_URL;
    }

    @Override
    public List<AiModelOption> getSuggestedModels() {
        return List.of(
                new AiModelOption("gpt-4o-mini", "GPT-4o mini"),
                new AiModelOption("gpt-4o", "GPT-4o"),
                new AiModelOption("gpt-4.1-mini", "GPT-4.1 mini")
        );
    }

    @Override
    public ProviderTestResult testConnection(String apiKey, String modelId, String customBaseUrl) {
        return httpExecutor.probeModelsEndpoint(
                getDisplayName(),
                URI.create(BASE_URL + "/models"),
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
        return chatHttpExecutor.generateOpenAiCompatible(
                getDisplayName(),
                URI.create(BASE_URL + "/chat/completions"),
                apiKey,
                modelId,
                messages
        );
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
        chatHttpExecutor.streamOpenAiCompatible(
                getDisplayName(),
                URI.create(BASE_URL + "/chat/completions"),
                apiKey,
                modelId,
                messages,
                onDelta,
                onComplete,
                onError
        );
    }
}
