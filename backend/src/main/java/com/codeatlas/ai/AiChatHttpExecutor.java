package com.codeatlas.ai;

import com.codeatlas.exception.ExternalServiceException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;

/**
 * Executes non-logging chat completions and SSE streaming requests against
 * OpenAI-compatible and Google Gemini endpoints using Java 21 HttpClient.
 */
@Component
public class AiChatHttpExecutor {

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final Duration requestTimeout;

    @Autowired
    public AiChatHttpExecutor(
            ObjectMapper objectMapper,
            @Value("${app.ai.provider-connect-timeout-ms:8000}") int connectTimeoutMs,
            @Value("${app.ai.chat-read-timeout-ms:90000}") int chatReadTimeoutMs
    ) {
        this(
                HttpClient.newBuilder()
                        .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                        .build(),
                objectMapper,
                Duration.ofMillis(chatReadTimeoutMs)
        );
    }

    AiChatHttpExecutor(HttpClient httpClient, ObjectMapper objectMapper, Duration requestTimeout) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.requestTimeout = requestTimeout;
    }

    public AiProvider.GenerationResult generateOpenAiCompatible(
            String providerLabel,
            URI chatCompletionsUri,
            String apiKey,
            String modelId,
            List<AiProvider.ChatMessageInput> messages
    ) {
        String requestBody = serializeOpenAiPayload(modelId, messages, false);
        HttpRequest request = buildPostRequest(
                chatCompletionsUri,
                Map.of(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey),
                requestBody
        );

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 400) {
                throw mapProviderHttpStatus(providerLabel, response.statusCode(), apiKey);
            }
            JsonNode root = objectMapper.readTree(response.body());
            String content = root.path("choices").path(0).path("message").path("content").asText("");
            if (content.isBlank()) {
                throw new ExternalServiceException(HttpStatus.BAD_GATEWAY, providerLabel + " returned an empty response.");
            }
            return new AiProvider.GenerationResult(content, modelId);
        } catch (ExternalServiceException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ExternalServiceException(HttpStatus.GATEWAY_TIMEOUT, providerLabel + " request was interrupted.");
        } catch (IOException ex) {
            throw new ExternalServiceException(HttpStatus.BAD_GATEWAY, providerLabel + " could not be reached or timed out.");
        }
    }

    public void streamOpenAiCompatible(
            String providerLabel,
            URI chatCompletionsUri,
            String apiKey,
            String modelId,
            List<AiProvider.ChatMessageInput> messages,
            Consumer<String> onDelta,
            Runnable onComplete,
            Consumer<Throwable> onError
    ) {
        String requestBody = serializeOpenAiPayload(modelId, messages, true);
        HttpRequest request = buildPostRequest(
                chatCompletionsUri,
                Map.of(
                        HttpHeaders.AUTHORIZATION, "Bearer " + apiKey,
                        HttpHeaders.ACCEPT, "text/event-stream"
                ),
                requestBody
        );

        boolean emittedAnyDelta = false;
        try {
            HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() >= 400) {
                closeQuietly(response.body());
                // Safe non-streaming fallback if provider rejects stream=true (e.g., 400 Bad Request)
                if (response.statusCode() == 400) {
                    AiProvider.GenerationResult fallback = generateOpenAiCompatible(
                            providerLabel, chatCompletionsUri, apiKey, modelId, messages
                    );
                    onDelta.accept(fallback.content());
                    onComplete.run();
                    return;
                }
                throw mapProviderHttpStatus(providerLabel, response.statusCode(), apiKey);
            }

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.startsWith("data:")) {
                        continue;
                    }
                    String data = line.substring(5).trim();
                    if (data.isEmpty()) {
                        continue;
                    }
                    if ("[DONE]".equals(data)) {
                        break;
                    }
                    JsonNode chunk = objectMapper.readTree(data);
                    JsonNode deltaNode = chunk.path("choices").path(0).path("delta").path("content");
                    if (!deltaNode.isMissingNode() && !deltaNode.isNull()) {
                        String text = deltaNode.asText("");
                        if (!text.isEmpty()) {
                            emittedAnyDelta = true;
                            onDelta.accept(text);
                        }
                    }
                }
            }

            if (!emittedAnyDelta) {
                AiProvider.GenerationResult fallback = generateOpenAiCompatible(
                        providerLabel, chatCompletionsUri, apiKey, modelId, messages
                );
                onDelta.accept(fallback.content());
            }
            onComplete.run();
        } catch (Throwable ex) {
            if (!emittedAnyDelta && ex instanceof IOException) {
                try {
                    AiProvider.GenerationResult fallback = generateOpenAiCompatible(
                            providerLabel, chatCompletionsUri, apiKey, modelId, messages
                    );
                    onDelta.accept(fallback.content());
                    onComplete.run();
                    return;
                } catch (Throwable fallbackEx) {
                    onError.accept(sanitizeError(fallbackEx, providerLabel, apiKey));
                    return;
                }
            }
            onError.accept(sanitizeError(ex, providerLabel, apiKey));
        }
    }

    public AiProvider.GenerationResult generateGemini(
            String providerLabel,
            URI generateUri,
            String apiKey,
            String modelId,
            List<AiProvider.ChatMessageInput> messages
    ) {
        String requestBody = serializeGeminiPayload(messages);
        HttpRequest request = buildPostRequest(
                generateUri,
                Map.of("x-goog-api-key", apiKey),
                requestBody
        );

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 400) {
                throw mapProviderHttpStatus(providerLabel, response.statusCode(), apiKey);
            }
            JsonNode root = objectMapper.readTree(response.body());
            String text = extractGeminiText(root);
            if (text.isBlank()) {
                throw new ExternalServiceException(HttpStatus.BAD_GATEWAY, providerLabel + " returned an empty response.");
            }
            return new AiProvider.GenerationResult(text, modelId);
        } catch (ExternalServiceException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ExternalServiceException(HttpStatus.GATEWAY_TIMEOUT, providerLabel + " request was interrupted.");
        } catch (IOException ex) {
            throw new ExternalServiceException(HttpStatus.BAD_GATEWAY, providerLabel + " could not be reached or timed out.");
        }
    }

    public void streamGemini(
            String providerLabel,
            URI streamUri,
            URI nonStreamFallbackUri,
            String apiKey,
            String modelId,
            List<AiProvider.ChatMessageInput> messages,
            Consumer<String> onDelta,
            Runnable onComplete,
            Consumer<Throwable> onError
    ) {
        String requestBody = serializeGeminiPayload(messages);
        HttpRequest request = buildPostRequest(
                streamUri,
                Map.of(
                        "x-goog-api-key", apiKey,
                        HttpHeaders.ACCEPT, "text/event-stream"
                ),
                requestBody
        );

        boolean emittedAnyDelta = false;
        try {
            HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() >= 400) {
                closeQuietly(response.body());
                if (response.statusCode() == 400 || response.statusCode() == 404) {
                    AiProvider.GenerationResult fallback = generateGemini(
                            providerLabel, nonStreamFallbackUri, apiKey, modelId, messages
                    );
                    onDelta.accept(fallback.content());
                    onComplete.run();
                    return;
                }
                throw mapProviderHttpStatus(providerLabel, response.statusCode(), apiKey);
            }

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.startsWith("data:")) {
                        continue;
                    }
                    String data = line.substring(5).trim();
                    if (data.isEmpty() || "[DONE]".equals(data)) {
                        continue;
                    }
                    JsonNode chunk = objectMapper.readTree(data);
                    String text = extractGeminiText(chunk);
                    if (!text.isEmpty()) {
                        emittedAnyDelta = true;
                        onDelta.accept(text);
                    }
                }
            }

            if (!emittedAnyDelta) {
                AiProvider.GenerationResult fallback = generateGemini(
                        providerLabel, nonStreamFallbackUri, apiKey, modelId, messages
                );
                onDelta.accept(fallback.content());
            }
            onComplete.run();
        } catch (Throwable ex) {
            if (!emittedAnyDelta && ex instanceof IOException) {
                try {
                    AiProvider.GenerationResult fallback = generateGemini(
                            providerLabel, nonStreamFallbackUri, apiKey, modelId, messages
                    );
                    onDelta.accept(fallback.content());
                    onComplete.run();
                    return;
                } catch (Throwable fallbackEx) {
                    onError.accept(sanitizeError(fallbackEx, providerLabel, apiKey));
                    return;
                }
            }
            onError.accept(sanitizeError(ex, providerLabel, apiKey));
        }
    }

    private HttpRequest buildPostRequest(URI uri, Map<String, String> headers, String jsonBody) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                .timeout(requestTimeout)
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .header(HttpHeaders.USER_AGENT, "CODEATLAS-AI/0.7")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8));
        headers.forEach(builder::header);
        return builder.build();
    }

    private String serializeOpenAiPayload(
            String modelId,
            List<AiProvider.ChatMessageInput> messages,
            boolean stream
    ) {
        try {
            List<Map<String, String>> formatted = messages.stream()
                    .map(m -> Map.of("role", m.role(), "content", m.content()))
                    .toList();
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("model", modelId);
            payload.put("messages", formatted);
            payload.put("stream", stream);
            return objectMapper.writeValueAsString(payload);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to serialize AI chat payload", ex);
        }
    }

    private String serializeGeminiPayload(List<AiProvider.ChatMessageInput> messages) {
        try {
            List<String> systemTexts = new ArrayList<>();
            List<Map<String, Object>> contents = new ArrayList<>();
            for (AiProvider.ChatMessageInput msg : messages) {
                if ("system".equalsIgnoreCase(msg.role())) {
                    if (msg.content() != null && !msg.content().isBlank()) {
                        systemTexts.add(msg.content());
                    }
                    continue;
                }
                String geminiRole = "assistant".equalsIgnoreCase(msg.role()) ? "model" : "user";
                contents.add(Map.of(
                        "role", geminiRole,
                        "parts", List.of(Map.of("text", msg.content()))
                ));
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            if (!systemTexts.isEmpty()) {
                payload.put("systemInstruction", Map.of(
                        "parts", List.of(Map.of("text", String.join("\n\n", systemTexts)))
                ));
            }
            payload.put("contents", contents);
            return objectMapper.writeValueAsString(payload);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to serialize Gemini chat payload", ex);
        }
    }

    private static String extractGeminiText(JsonNode root) {
        JsonNode parts = root.path("candidates").path(0).path("content").path("parts");
        if (!parts.isArray()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : parts) {
            String t = part.path("text").asText("");
            if (!t.isEmpty()) {
                sb.append(t);
            }
        }
        return sb.toString();
    }

    private static ExternalServiceException mapProviderHttpStatus(
            String providerLabel,
            int statusCode,
            String secretKey
    ) {
        ExternalServiceException ex = switch (statusCode) {
            case 401 -> new ExternalServiceException(
                    HttpStatus.UNAUTHORIZED,
                    providerLabel + " rejected the supplied API key (401 Unauthorized)."
            );
            case 403 -> new ExternalServiceException(
                    HttpStatus.FORBIDDEN,
                    "The supplied API key lacks permission for " + providerLabel + "."
            );
            case 429 -> new ExternalServiceException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    providerLabel + " rate limit reached (429). Please retry shortly."
            );
            case 404 -> new ExternalServiceException(
                    HttpStatus.BAD_REQUEST,
                    providerLabel + " model or endpoint was not found (404)."
            );
            default -> new ExternalServiceException(
                    HttpStatus.BAD_GATEWAY,
                    providerLabel + " returned HTTP " + statusCode + " during generation."
            );
        };
        if (secretKey != null && !secretKey.isBlank() && ex.getMessage().contains(secretKey)) {
            return new ExternalServiceException(ex.getStatus(), ex.getMessage().replace(secretKey, "[REDACTED]"));
        }
        return ex;
    }

    private static ExternalServiceException sanitizeError(
            Throwable ex,
            String providerLabel,
            String secretKey
    ) {
        if (ex instanceof ExternalServiceException ese) {
            String msg = ese.getMessage();
            if (msg != null && secretKey != null && !secretKey.isBlank()) {
                msg = msg.replace(secretKey, "[REDACTED]");
            }
            return new ExternalServiceException(ese.getStatus(), msg);
        }
        return new ExternalServiceException(
                HttpStatus.BAD_GATEWAY,
                providerLabel + " encountered a streaming error."
        );
    }

    private static void closeQuietly(InputStream is) {
        if (is != null) {
            try {
                is.close();
            } catch (IOException ignored) {
            }
        }
    }
}
