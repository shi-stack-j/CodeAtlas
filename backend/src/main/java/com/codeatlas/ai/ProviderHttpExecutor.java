package com.codeatlas.ai;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Locale;
import java.util.Map;

/**
 * Executes bounded, non-logging HTTP connectivity checks against external AI provider model endpoints.
 */
@Component
public class ProviderHttpExecutor {

    private final RestClient restClient;

    @org.springframework.beans.factory.annotation.Autowired
    public ProviderHttpExecutor(
            RestClient.Builder builder,
            @Value("${app.ai.provider-connect-timeout-ms:8000}") int connectTimeoutMs,
            @Value("${app.ai.provider-read-timeout-ms:12000}") int readTimeoutMs
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeoutMs);
        requestFactory.setReadTimeout(readTimeoutMs);

        this.restClient = builder
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.ACCEPT, "application/json")
                .defaultHeader(HttpHeaders.USER_AGENT, "CODEATLAS-AI/0.7")
                .build();
    }

    ProviderHttpExecutor(RestClient restClient) {
        this.restClient = restClient;
    }

    public AiProvider.ProviderTestResult probeModelsEndpoint(
            String providerLabel,
            URI endpointUri,
            Map<String, String> authHeaders,
            String expectedModelId,
            boolean checkOpenAiModelList,
            boolean checkGeminiModelList
    ) {
        try {
            JsonNode body = getJson(endpointUri, authHeaders);

            if (expectedModelId != null && !expectedModelId.isBlank() && body != null) {
                if (checkOpenAiModelList && body.has("data") && body.get("data").isArray()) {
                    return validateOpenAiModel(providerLabel, body.get("data"), expectedModelId.trim());
                }
                if (checkGeminiModelList && body.has("models") && body.get("models").isArray()) {
                    return validateGeminiModel(providerLabel, endpointUri, authHeaders, body.get("models"), expectedModelId);
                }
            }

            return new AiProvider.ProviderTestResult(
                    true,
                    "CONNECTED",
                    "Successfully connected to " + providerLabel + "."
            );
        } catch (RestClientResponseException ex) {
            return mapHttpFailure(providerLabel, ex.getStatusCode());
        } catch (ResourceAccessException ex) {
            return new AiProvider.ProviderTestResult(
                    false,
                    "PROVIDER_UNAVAILABLE",
                    providerLabel + " could not be reached or timed out."
            );
        }
    }

    private AiProvider.ProviderTestResult validateOpenAiModel(
            String providerLabel,
            JsonNode dataArray,
            String expectedModelId
    ) {
        boolean found = false;
        for (JsonNode item : dataArray) {
            if (expectedModelId.equalsIgnoreCase(item.path("id").asText())) {
                found = true;
                break;
            }
        }
        if (!found && dataArray.size() > 0) {
            return new AiProvider.ProviderTestResult(
                    true,
                    "CONNECTED",
                    "Connected to " + providerLabel + ". Model \"" + expectedModelId
                            + "\" was not listed in /models; verify availability before running prompts."
            );
        }
        return new AiProvider.ProviderTestResult(
                true,
                "CONNECTED",
                "Successfully connected to " + providerLabel + "."
        );
    }

    private AiProvider.ProviderTestResult validateGeminiModel(
            String providerLabel,
            URI listEndpointUri,
            Map<String, String> authHeaders,
            JsonNode modelsArray,
            String rawExpectedModelId
    ) {
        String normalizedExpected = normalizeGeminiModelId(rawExpectedModelId);
        if (normalizedExpected.isEmpty()) {
            return new AiProvider.ProviderTestResult(
                    true,
                    "CONNECTED",
                    "Successfully connected to " + providerLabel + "."
            );
        }

        JsonNode matchedModel = findGeminiModelNode(modelsArray, normalizedExpected);

        // Fallback to direct GetModel lookup if ListModels was paginated or omitted an alias/preview model
        if (matchedModel == null) {
            matchedModel = fetchSingleGeminiModelQuietly(listEndpointUri, authHeaders, normalizedExpected);
        }

        if (matchedModel != null) {
            boolean supportsGenerateContent = supportsGeminiGenerateContent(matchedModel);
            if (!supportsGenerateContent) {
                return new AiProvider.ProviderTestResult(
                        true,
                        "CONNECTED",
                        "Connected to " + providerLabel + ". Model \"" + normalizedExpected
                                + "\" does not advertise generateContent in supportedGenerationMethods."
                );
            }
            return new AiProvider.ProviderTestResult(
                    true,
                    "CONNECTED",
                    "Successfully connected to " + providerLabel + ". Model \"" + normalizedExpected
                            + "\" verified (generateContent supported)."
            );
        }

        // Authentication succeeded via ListModels; do not treat catalog omission as a failed connection
        return new AiProvider.ProviderTestResult(
                true,
                "CONNECTED",
                "Connected to " + providerLabel + ". Authentication succeeded (model \"" + normalizedExpected
                        + "\" was not listed in public model metadata)."
        );
    }

    private JsonNode fetchSingleGeminiModelQuietly(
            URI listEndpointUri,
            Map<String, String> authHeaders,
            String normalizedModelId
    ) {
        try {
            URI singleModelUri = UriComponentsBuilder.fromUri(listEndpointUri)
                    .replaceQuery(null)
                    .pathSegment(normalizedModelId)
                    .build()
                    .encode()
                    .toUri();
            return getJson(singleModelUri, authHeaders);
        } catch (RestClientResponseException | ResourceAccessException ex) {
            return null;
        }
    }

    private JsonNode getJson(URI uri, Map<String, String> authHeaders) {
        RestClient.RequestHeadersSpec<?> spec = restClient.get().uri(uri);
        for (Map.Entry<String, String> header : authHeaders.entrySet()) {
            spec = spec.header(header.getKey(), header.getValue());
        }
        return spec.retrieve().body(JsonNode.class);
    }

    private static JsonNode findGeminiModelNode(JsonNode modelsArray, String normalizedExpected) {
        for (JsonNode item : modelsArray) {
            String normalizedItemName = normalizeGeminiModelId(item.path("name").asText());
            if (!normalizedItemName.isEmpty() && normalizedItemName.equalsIgnoreCase(normalizedExpected)) {
                return item;
            }
        }
        return null;
    }

    static String normalizeGeminiModelId(String rawModelId) {
        if (rawModelId == null) {
            return "";
        }
        String trimmed = rawModelId.trim();
        while (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1);
        }
        if (trimmed.toLowerCase(Locale.ROOT).startsWith("models/")) {
            trimmed = trimmed.substring("models/".length());
        }
        return trimmed.trim();
    }

    private static boolean supportsGeminiGenerateContent(JsonNode modelNode) {
        JsonNode methods = modelNode.path("supportedGenerationMethods");
        if (!methods.isArray() || methods.isEmpty()) {
            // If metadata omits supportedGenerationMethods, do not falsely reject
            return true;
        }
        for (JsonNode method : methods) {
            if ("generateContent".equalsIgnoreCase(method.asText())) {
                return true;
            }
        }
        return false;
    }

    private static AiProvider.ProviderTestResult mapHttpFailure(String providerLabel, HttpStatusCode status) {
        if (status == HttpStatus.UNAUTHORIZED) {
            return new AiProvider.ProviderTestResult(
                    false,
                    "INVALID_API_KEY",
                    providerLabel + " rejected the supplied API key (401 Unauthorized)."
            );
        }
        if (status == HttpStatus.FORBIDDEN) {
            return new AiProvider.ProviderTestResult(
                    false,
                    "INSUFFICIENT_PERMISSIONS",
                    "The supplied API key does not have sufficient permissions for " + providerLabel + "."
            );
        }
        if (status == HttpStatus.TOO_MANY_REQUESTS) {
            return new AiProvider.ProviderTestResult(
                    false,
                    "RATE_LIMITED",
                    providerLabel + " rate limit reached (429). Wait briefly and test again."
            );
        }
        if (status == HttpStatus.NOT_FOUND) {
            return new AiProvider.ProviderTestResult(
                    false,
                    "INVALID_ENDPOINT",
                    providerLabel + " endpoint was not found (404). Verify the base URL or model."
            );
        }
        return new AiProvider.ProviderTestResult(
                false,
                "PROVIDER_UNAVAILABLE",
                providerLabel + " returned HTTP " + status.value() + "."
        );
    }
}
