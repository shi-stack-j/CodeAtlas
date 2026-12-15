package com.codeatlas.ai;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ProviderHttpExecutorGeminiTest {

    @Test
    void normalizesGeminiModelIdentifiers() {
        assertThat(ProviderHttpExecutor.normalizeGeminiModelId("gemini-3.8-flash"))
                .isEqualTo("gemini-3.8-flash");
        assertThat(ProviderHttpExecutor.normalizeGeminiModelId("models/gemini-3.8-flash"))
                .isEqualTo("gemini-3.8-flash");
        assertThat(ProviderHttpExecutor.normalizeGeminiModelId(" /models/gemini-3.8-flash "))
                .isEqualTo("gemini-3.8-flash");
    }

    @Test
    void matchesNormalizedGeminiModelInListModelsAndVerifiesGenerateContent() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GeminiProvider provider = new GeminiProvider(new ProviderHttpExecutor(builder.build()));

        String listJson = """
                {
                  "models": [
                    {
                      "name": "models/gemini-3.8-flash",
                      "supportedGenerationMethods": ["generateContent", "countTokens"]
                    }
                  ]
                }
                """;

        // 1. User enters bare ID "gemini-3.8-flash"
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("x-goog-api-key", "test-key"))
                .andRespond(withSuccess(listJson, MediaType.APPLICATION_JSON));

        var bareResult = provider.testConnection("test-key", "gemini-3.8-flash", null);
        assertThat(bareResult.success()).isTrue();
        assertThat(bareResult.code()).isEqualTo("CONNECTED");
        assertThat(bareResult.message()).contains("generateContent supported");
        assertThat(bareResult.message()).doesNotContain("not listed");
        server.verify();
        server.reset();

        // 2. User enters prefixed ID "models/gemini-3.8-flash"
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(listJson, MediaType.APPLICATION_JSON));

        var prefixedResult = provider.testConnection("test-key", "models/gemini-3.8-flash", null);
        assertThat(prefixedResult.success()).isTrue();
        assertThat(prefixedResult.message()).contains("generateContent supported");
        server.verify();
    }

    @Test
    void fallsBackToDirectGetModelAndRemainsConnectedWhenCatalogOmitsPreviewModel() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GeminiProvider provider = new GeminiProvider(new ProviderHttpExecutor(builder.build()));

        String otherModelsJson = """
                {
                  "models": [
                    {
                      "name": "models/gemini-2.5-flash",
                      "supportedGenerationMethods": ["generateContent"]
                    }
                  ]
                }
                """;

        String directModelJson = """
                {
                  "name": "models/gemini-3.8-flash",
                  "supportedGenerationMethods": ["generateContent", "countTokens"]
                }
                """;

        // Case A: omitted from ListModels, resolved via direct GetModel
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000"))
                .andRespond(withSuccess(otherModelsJson, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash"))
                .andRespond(withSuccess(directModelJson, MediaType.APPLICATION_JSON));

        var directResult = provider.testConnection("test-key", "gemini-3.8-flash", null);
        assertThat(directResult.success()).isTrue();
        assertThat(directResult.code()).isEqualTo("CONNECTED");
        assertThat(directResult.message()).contains("generateContent supported");
        server.verify();
        server.reset();

        // Case B: omitted from both ListModels and GetModel (404), but auth succeeded -> still CONNECTED
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000"))
                .andRespond(withSuccess(otherModelsJson, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        var unlistedResult = provider.testConnection("test-key", "gemini-3.8-flash", null);
        assertThat(unlistedResult.success()).isTrue();
        assertThat(unlistedResult.code()).isEqualTo("CONNECTED");
        assertThat(unlistedResult.message()).contains("Authentication succeeded");
        server.verify();
    }

    @Test
    void warnsWhenModelDoesNotAdvertiseGenerateContentAndFailsOnUnauthorized() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GeminiProvider provider = new GeminiProvider(new ProviderHttpExecutor(builder.build()));

        String embedOnlyJson = """
                {
                  "models": [
                    {
                      "name": "models/text-embedding-004",
                      "supportedGenerationMethods": ["embedContent"]
                    }
                  ]
                }
                """;

        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000"))
                .andRespond(withSuccess(embedOnlyJson, MediaType.APPLICATION_JSON));

        var embedResult = provider.testConnection("test-key", "text-embedding-004", null);
        assertThat(embedResult.success()).isTrue();
        assertThat(embedResult.message()).contains("does not advertise generateContent");
        server.verify();
        server.reset();

        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        var invalidKeyResult = provider.testConnection("bad-key", "gemini-3.8-flash", null);
        assertThat(invalidKeyResult.success()).isFalse();
        assertThat(invalidKeyResult.code()).isEqualTo("INVALID_API_KEY");
        server.verify();
    }
}
