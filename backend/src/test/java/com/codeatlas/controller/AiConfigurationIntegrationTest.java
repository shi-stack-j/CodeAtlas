package com.codeatlas.controller;

import com.codeatlas.ai.AiProvider;
import com.codeatlas.ai.ProviderHttpExecutor;
import com.codeatlas.entity.AiProviderConfiguration;
import com.codeatlas.entity.CredentialMode;
import com.codeatlas.entity.OtpPurpose;
import com.codeatlas.repository.AiProviderConfigurationRepository;
import com.codeatlas.repository.EmailOtpChallengeRepository;
import com.codeatlas.repository.EmailOtpDailyQuotaRepository;
import com.codeatlas.repository.RefreshTokenRepository;
import com.codeatlas.repository.UserRepository;
import com.codeatlas.service.AiCredentialEncryptionService;
import com.codeatlas.service.OtpEmailSender;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class AiConfigurationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private AiProviderConfigurationRepository configurationRepository;

    @Autowired
    private AiCredentialEncryptionService encryptionService;

    @MockitoBean
    private ProviderHttpExecutor providerHttpExecutor;

    @MockitoBean
    private OtpEmailSender otpEmailSender;

    @Autowired
    private EmailOtpChallengeRepository otpChallengeRepository;

    @Autowired
    private EmailOtpDailyQuotaRepository otpDailyQuotaRepository;

    @BeforeEach
    void cleanDatabase() {
        reset(otpEmailSender);
        configurationRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        otpChallengeRepository.deleteAll();
        otpDailyQuotaRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void requiresAuthenticationForAllAiEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/ai/providers"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/ai/configurations"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/ai/configurations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/ai/providers/test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void listsSupportedProvidersAndManagesEncryptedSavedCredentials() throws Exception {
        String aliceToken = registerAndLogin("Alice", "alice.ai@example.com", "StrongPassword123");

        mockMvc.perform(get("/api/v1/ai/providers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].id").value("GEMINI"))
                .andExpect(jsonPath("$[1].id").value("OPENAI"))
                .andExpect(jsonPath("$[2].id").value("GROQ"))
                .andExpect(jsonPath("$[3].id").value("CUSTOM_OPENAI_COMPATIBLE"));

        String rawKey = "AIzaSyExampleSecretKey6789";
        String createPayload = """
                {
                  "providerId": "GEMINI",
                  "selectedModelId": "gemini-2.5-flash",
                  "credentialMode": "SAVED",
                  "apiKey": "AIzaSyExampleSecretKey6789"
                }
                """;

        MvcResult createRes = mockMvc.perform(post("/api/v1/ai/configurations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.providerId").value("GEMINI"))
                .andExpect(jsonPath("$.credentialMode").value("SAVED"))
                .andExpect(jsonPath("$.hasSavedCredential").value(true))
                .andExpect(jsonPath("$.maskedApiKey").value("••••••••••••6789"))
                .andReturn();

        String responseBody = createRes.getResponse().getContentAsString();
        assertThat(responseBody).doesNotContain(rawKey);

        String configId = objectMapper.readTree(responseBody).get("id").asText();

        // Duplicate provider for same user rejected
        mockMvc.perform(post("/api/v1/ai/configurations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isConflict());

        // Verify database stores AES-GCM ciphertext + IV and never plaintext
        AiProviderConfiguration persisted = configurationRepository.findAll().get(0);
        assertThat(persisted.getEncryptedApiKey()).isNotBlank().isNotEqualTo(rawKey);
        assertThat(persisted.getEncryptionIv()).isNotBlank();
        assertThat(encryptionService.decrypt(persisted.getEncryptedApiKey(), persisted.getEncryptionIv()))
                .isEqualTo(rawKey);

        String initialIv = persisted.getEncryptionIv();

        // Update model while leaving apiKey empty preserves saved encrypted credential
        String updateModelOnly = """
                {
                  "providerId": "GEMINI",
                  "selectedModelId": "gemini-2.5-pro",
                  "credentialMode": "SAVED",
                  "apiKey": ""
                }
                """;

        mockMvc.perform(put("/api/v1/ai/configurations/" + configId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateModelOnly))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selectedModelId").value("gemini-2.5-pro"))
                .andExpect(jsonPath("$.maskedApiKey").value("••••••••••••6789"));

        AiProviderConfiguration afterModelUpdate = configurationRepository.findAll().get(0);
        assertThat(afterModelUpdate.getEncryptionIv()).isEqualTo(initialIv);

        // Update with a new API key rotates IV and ciphertext
        String updateNewKey = """
                {
                  "providerId": "GEMINI",
                  "selectedModelId": "gemini-2.5-pro",
                  "credentialMode": "SAVED",
                  "apiKey": "AIzaSyRotatedKey4321"
                }
                """;

        mockMvc.perform(put("/api/v1/ai/configurations/" + configId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateNewKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maskedApiKey").value("••••••••••••4321"));

        AiProviderConfiguration afterKeyUpdate = configurationRepository.findAll().get(0);
        assertThat(afterKeyUpdate.getEncryptionIv()).isNotEqualTo(initialIv);
        assertThat(encryptionService.decrypt(afterKeyUpdate.getEncryptedApiKey(), afterKeyUpdate.getEncryptionIv()))
                .isEqualTo("AIzaSyRotatedKey4321");
    }

    @Test
    void sessionOnlyCredentialsAreNeverPersistedAndSwitchWipesStoredSecrets() throws Exception {
        String token = registerAndLogin("Session User", "session.ai@example.com", "StrongPassword123");

        String sessionPayload = """
                {
                  "providerId": "OPENAI",
                  "selectedModelId": "gpt-4o-mini",
                  "credentialMode": "SESSION_ONLY",
                  "apiKey": "sk-session-should-not-persist-9999"
                }
                """;

        MvcResult res = mockMvc.perform(post("/api/v1/ai/configurations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.credentialMode").value("SESSION_ONLY"))
                .andExpect(jsonPath("$.hasSavedCredential").value(false))
                .andExpect(jsonPath("$.maskedApiKey").isEmpty())
                .andReturn();

        assertThat(res.getResponse().getContentAsString()).doesNotContain("sk-session-should-not-persist-9999");

        AiProviderConfiguration stored = configurationRepository.findAll().get(0);
        assertThat(stored.getEncryptedApiKey()).isNull();
        assertThat(stored.getEncryptionIv()).isNull();
        assertThat(stored.getMaskedApiKey()).isNull();

        // Also test switching SAVED -> SESSION_ONLY wipes previously stored ciphertext
        String groqSaved = """
                {
                  "providerId": "GROQ",
                  "selectedModelId": "llama-3.3-70b-versatile",
                  "credentialMode": "SAVED",
                  "apiKey": "gsk_saved_secret_1111"
                }
                """;
        MvcResult groqCreate = mockMvc.perform(post("/api/v1/ai/configurations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(groqSaved))
                .andExpect(status().isCreated())
                .andReturn();

        String groqId = objectMapper.readTree(groqCreate.getResponse().getContentAsString()).get("id").asText();

        String switchToSession = """
                {
                  "providerId": "GROQ",
                  "selectedModelId": "llama-3.3-70b-versatile",
                  "credentialMode": "SESSION_ONLY"
                }
                """;
        mockMvc.perform(put("/api/v1/ai/configurations/" + groqId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(switchToSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasSavedCredential").value(false))
                .andExpect(jsonPath("$.maskedApiKey").isEmpty());

        AiProviderConfiguration groqAfter = configurationRepository.findById(
                java.util.UUID.fromString(groqId)
        ).orElseThrow();
        assertThat(groqAfter.getCredentialMode()).isEqualTo(CredentialMode.SESSION_ONLY);
        assertThat(groqAfter.getEncryptedApiKey()).isNull();
        assertThat(groqAfter.getEncryptionIv()).isNull();
    }

    @Test
    void enforcesOwnershipIsolationTestsConnectionAndSanitizesErrors() throws Exception {
        String aliceToken = registerAndLogin("Alice", "alice.own@example.com", "StrongPassword123");
        String bobToken = registerAndLogin("Bob", "bob.own@example.com", "StrongPassword123");

        String createOpenAi = """
                {
                  "providerId": "OPENAI",
                  "selectedModelId": "gpt-4o-mini",
                  "credentialMode": "SAVED",
                  "apiKey": "sk-alice-key-8888"
                }
                """;

        MvcResult created = mockMvc.perform(post("/api/v1/ai/configurations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createOpenAi))
                .andExpect(status().isCreated())
                .andReturn();
        String aliceConfigId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        // Bob cannot update, delete, or test Alice's configuration
        mockMvc.perform(put("/api/v1/ai/configurations/" + aliceConfigId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createOpenAi))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/ai/configurations/" + aliceConfigId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isNotFound());

        String bobTestAliceConfig = """
                {
                  "configurationId": "%s",
                  "providerId": "OPENAI",
                  "selectedModelId": "gpt-4o-mini",
                  "credentialMode": "SAVED"
                }
                """.formatted(aliceConfigId);
        mockMvc.perform(post("/api/v1/ai/providers/test")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bobTestAliceConfig))
                .andExpect(status().isNotFound());

        // Test connection succeeds using Alice's decrypted saved key
        when(providerHttpExecutor.probeModelsEndpoint(
                eq("OpenAI"), any(), anyMap(), eq("gpt-4o-mini"), eq(true), eq(false)
        )).thenReturn(new AiProvider.ProviderTestResult(
                true, "CONNECTED", "Successfully connected to OpenAI."
        ));

        String aliceTestSaved = """
                {
                  "configurationId": "%s",
                  "providerId": "OPENAI",
                  "selectedModelId": "gpt-4o-mini",
                  "credentialMode": "SAVED"
                }
                """.formatted(aliceConfigId);

        mockMvc.perform(post("/api/v1/ai/providers/test")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aliceTestSaved))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.connectionStatus").value("CONNECTED"));

        // Invalid API key error handling never echoes supplied key
        String badSessionKey = "sk-bad-secret-value-0000";
        when(providerHttpExecutor.probeModelsEndpoint(
                eq("OpenAI"), any(), anyMap(), eq("gpt-4o-mini"), eq(true), eq(false)
        )).thenReturn(new AiProvider.ProviderTestResult(
                false, "INVALID_API_KEY", "OpenAI rejected key " + badSessionKey
        ));

        String aliceTestBadKey = """
                {
                  "configurationId": "%s",
                  "providerId": "OPENAI",
                  "selectedModelId": "gpt-4o-mini",
                  "credentialMode": "SESSION_ONLY",
                  "apiKey": "%s"
                }
                """.formatted(aliceConfigId, badSessionKey);

        MvcResult badRes = mockMvc.perform(post("/api/v1/ai/providers/test")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aliceTestBadKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.connectionStatus").value("FAILED"))
                .andExpect(jsonPath("$.code").value("INVALID_API_KEY"))
                .andReturn();

        assertThat(badRes.getResponse().getContentAsString()).doesNotContain(badSessionKey);

        // Custom endpoint SSRF rejection
        String ssrfCustomConfig = """
                {
                  "providerId": "CUSTOM_OPENAI_COMPATIBLE",
                  "selectedModelId": "custom-model",
                  "credentialMode": "SESSION_ONLY",
                  "customBaseUrl": "http://localhost:8080/v1"
                }
                """;
        mockMvc.perform(post("/api/v1/ai/configurations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ssrfCustomConfig))
                .andExpect(status().isBadRequest());

        // Alice deletes configuration cleanly
        mockMvc.perform(delete("/api/v1/ai/configurations/" + aliceConfigId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk());

        assertThat(configurationRepository.findById(java.util.UUID.fromString(aliceConfigId))).isEmpty();
    }

    private String registerAndLogin(String name, String email, String password) throws Exception {
        String registerBody = objectMapper.writeValueAsString(new java.util.LinkedHashMap<>() {{
            put("name", name);
            put("email", email);
            put("password", password);
        }});
        MvcResult step1 = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody))
                .andExpect(status().isAccepted())
                .andReturn();

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(otpEmailSender, atLeastOnce()).sendOtpEmail(
                eq(email.trim().toLowerCase()), anyString(), otpCaptor.capture(), eq(OtpPurpose.REGISTER), anyLong());

        UUID challengeId = UUID.fromString(objectMapper.readTree(step1.getResponse().getContentAsString())
                .get("challengeId").asText());
        String verifyBody = objectMapper.writeValueAsString(new java.util.LinkedHashMap<>() {{
            put("challengeId", challengeId.toString());
            put("email", email);
            put("otp", otpCaptor.getValue());
        }});
        mockMvc.perform(post("/api/v1/auth/register/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifyBody))
                .andExpect(status().isCreated());
        reset(otpEmailSender);

        String loginBody = objectMapper.writeValueAsString(new java.util.LinkedHashMap<>() {{
            put("email", email);
            put("password", password);
        }});
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }
}
