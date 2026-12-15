package com.codeatlas.ai;

import com.codeatlas.entity.AiProviderId;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@Component
public class GroqProvider implements AiProvider {

    private static final String BASE_URL = "https://api.groq.com/openai/v1";

    private final ProviderHttpExecutor httpExecutor;
    private final AiChatHttpExecutor chatHttpExecutor;

    public GroqProvider(ProviderHttpExecutor httpExecutor, AiChatHttpExecutor chatHttpExecutor) {
        this.httpExecutor = httpExecutor;
        this.chatHttpExecutor = chatHttpExecutor;
    }

    @Override
    public AiProviderId getProviderId() {
        return AiProviderId.GROQ;
    }

    @Override
    public String getDisplayName() {
        return "Groq";
    }

    @Override
    public String getDescription() {
        return "Groq Cloud LPU inference via OpenAI-compatible Bearer authentication.";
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
                new AiModelOption("llama-3.3-70b-versatile", "Llama 3.3 70B Versatile"),
                new AiModelOption("llama-3.1-8b-instant", "Llama 3.1 8B Instant"),
                new AiModelOption("mixtral-8x7b-32768", "Mixtral 8x7B")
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
