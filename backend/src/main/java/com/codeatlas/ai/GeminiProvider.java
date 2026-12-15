package com.codeatlas.ai;

import com.codeatlas.entity.AiProviderId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@Component
public class GeminiProvider implements AiProvider {

    private static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta";

    private final ProviderHttpExecutor httpExecutor;
    private final AiChatHttpExecutor chatHttpExecutor;

    @Autowired
    public GeminiProvider(ProviderHttpExecutor httpExecutor, AiChatHttpExecutor chatHttpExecutor) {
        this.httpExecutor = httpExecutor;
        this.chatHttpExecutor = chatHttpExecutor;
    }

    GeminiProvider(ProviderHttpExecutor httpExecutor) {
        this(httpExecutor, null);
    }

    @Override
    public AiProviderId getProviderId() {
        return AiProviderId.GEMINI;
    }

    @Override
    public String getDisplayName() {
        return "Google Gemini";
    }

    @Override
    public String getDescription() {
        return "Google Gemini models via Generative Language API using x-goog-api-key authentication.";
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
                new AiModelOption("gemini-2.5-flash", "Gemini 2.5 Flash"),
                new AiModelOption("gemini-2.5-pro", "Gemini 2.5 Pro"),
                new AiModelOption("gemini-2.0-flash", "Gemini 2.0 Flash")
        );
    }

    @Override
    public ProviderTestResult testConnection(String apiKey, String modelId, String customBaseUrl) {
        return httpExecutor.probeModelsEndpoint(
                getDisplayName(),
                URI.create(BASE_URL + "/models?pageSize=1000"),
                Map.of("x-goog-api-key", apiKey),
                modelId,
                false,
                true
        );
    }

    @Override
    public GenerationResult generateCompletion(
            String apiKey,
            String modelId,
            String customBaseUrl,
            List<ChatMessageInput> messages
    ) {
        String normalizedModel = ProviderHttpExecutor.normalizeGeminiModelId(modelId);
        URI generateUri = buildGeminiActionUri(normalizedModel, "generateContent", false);
        return chatHttpExecutor.generateGemini(getDisplayName(), generateUri, apiKey, normalizedModel, messages);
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
        String normalizedModel = ProviderHttpExecutor.normalizeGeminiModelId(modelId);
        URI streamUri = buildGeminiActionUri(normalizedModel, "streamGenerateContent", true);
        URI fallbackUri = buildGeminiActionUri(normalizedModel, "generateContent", false);
        chatHttpExecutor.streamGemini(
                getDisplayName(), streamUri, fallbackUri, apiKey, normalizedModel, messages,
                onDelta, onComplete, onError
        );
    }

    private static URI buildGeminiActionUri(String normalizedModel, String action, boolean sse) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(BASE_URL)
                .pathSegment("models", normalizedModel + ":" + action);
        if (sse) {
            builder.queryParam("alt", "sse");
        }
        return builder.build().encode().toUri();
    }
}
