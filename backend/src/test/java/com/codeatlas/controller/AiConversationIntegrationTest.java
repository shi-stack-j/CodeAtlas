package com.codeatlas.controller;

import com.codeatlas.ai.AiChatHttpExecutor;
import com.codeatlas.ai.AiProvider;
import com.codeatlas.entity.*;
import com.codeatlas.exception.ExternalServiceException;
import com.codeatlas.repository.*;
import com.codeatlas.service.OtpEmailSender;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.net.URI;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class AiConversationIntegrationTest {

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
    private AiConversationRepository conversationRepository;

    @Autowired
    private AiMessageRepository messageRepository;

    @MockitoBean
    private AiChatHttpExecutor aiChatHttpExecutor;

    @MockitoBean
    private OtpEmailSender otpEmailSender;

    @Autowired
    private EmailOtpChallengeRepository otpChallengeRepository;

    @Autowired
    private EmailOtpDailyQuotaRepository otpDailyQuotaRepository;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        reset(otpEmailSender);
        messageRepository.deleteAll();
        conversationRepository.deleteAll();
        configurationRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        otpChallengeRepository.deleteAll();
        otpDailyQuotaRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void requiresAuthenticationForConversationEndpoints() throws Exception {
        UUID randomId = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/ai/conversations"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/ai/conversations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/ai/conversations/" + randomId))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(patch("/api/v1/ai/conversations/" + randomId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Updated\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/v1/ai/conversations/" + randomId))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/ai/conversations/" + randomId + "/messages"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/ai/conversations/" + randomId + "/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Hello\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/ai/conversations/" + randomId + "/messages/stream")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Hello\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void supportsConversationCrudAndEnforcesUserOwnership() throws Exception {
        String aliceToken = registerAndLogin("Alice", "alice.chat@example.com", "StrongPassword123");
        String bobToken = registerAndLogin("Bob", "bob.chat@example.com", "StrongPassword123");

        String aliceConfigId = createProviderConfig(
                aliceToken, "OPENAI", "gpt-4o-mini", "SAVED", "sk-alice-secret-key-9999", null
        );

        MvcResult createResult = mockMvc.perform(post("/api/v1/ai/conversations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "configurationId": "%s",
                                  "title": "Spring Security Architecture"
                                }
                                """.formatted(aliceConfigId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Spring Security Architecture"))
                .andExpect(jsonPath("$.providerId").value("OPENAI"))
                .andExpect(jsonPath("$.modelId").value("gpt-4o-mini"))
                .andExpect(jsonPath("$.messageCount").value(0))
                .andReturn();

        String convId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .get("id").asText();

        mockMvc.perform(get("/api/v1/ai/conversations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(convId));

        mockMvc.perform(patch("/api/v1/ai/conversations/" + convId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Renamed Chat\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Renamed Chat"));

        // IDOR protection: Bob cannot inspect, rename, read messages, send, or delete Alice's conversation
        mockMvc.perform(get("/api/v1/ai/conversations/" + convId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/v1/ai/conversations/" + convId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Hijacked\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/ai/conversations/" + convId + "/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/ai/conversations/" + convId + "/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Intrusion attempt\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/ai/conversations/" + convId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isNotFound());

        // Bob's conversation list remains empty
        mockMvc.perform(get("/api/v1/ai/conversations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        // Alice deletes her conversation
        mockMvc.perform(delete("/api/v1/ai/conversations/" + convId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/ai/conversations/" + convId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void sendsMessagesWithSavedAndSessionOnlyCredentialsAndMaintainsContext() throws Exception {
        String token = registerAndLogin("Dev", "dev.chat@example.com", "StrongPassword123");

        String savedOpenAiConfigId = createProviderConfig(
                token, "OPENAI", "gpt-4o-mini", "SAVED", "sk-saved-openai-key-1234", null
        );
        String sessionGroqConfigId = createProviderConfig(
                token, "GROQ", "llama-3.3-70b-versatile", "SESSION_ONLY", null, null
        );

        String convId = createConversation(token, savedOpenAiConfigId, null);

        when(aiChatHttpExecutor.generateOpenAiCompatible(
                eq("OpenAI"),
                any(URI.class),
                eq("sk-saved-openai-key-1234"),
                eq("gpt-4o-mini"),
                argThat(msgs -> msgs.size() == 1 && "Explain Spring IoC".equals(msgs.get(0).content()))
        )).thenReturn(new AiProvider.GenerationResult("Spring IoC manages bean lifecycles via ApplicationContext.", "gpt-4o-mini"));

        // First turn uses decrypted SAVED credential and auto-titles the conversation
        MvcResult firstTurn = mockMvc.perform(post("/api/v1/ai/conversations/" + convId + "/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "content": "Explain Spring IoC"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversation.title").value("Explain Spring IoC"))
                .andExpect(jsonPath("$.conversation.messageCount").value(2))
                .andExpect(jsonPath("$.userMessage.role").value("USER"))
                .andExpect(jsonPath("$.assistantMessage.role").value("ASSISTANT"))
                .andExpect(jsonPath("$.assistantMessage.content")
                        .value("Spring IoC manages bean lifecycles via ApplicationContext."))
                .andReturn();

        assertThat(firstTurn.getResponse().getContentAsString()).doesNotContain("sk-saved-openai-key-1234");

        // Switching to SESSION_ONLY provider without key must fail cleanly
        mockMvc.perform(post("/api/v1/ai/conversations/" + convId + "/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "configurationId": "%s",
                                  "content": "Give an example"
                                }
                                """.formatted(sessionGroqConfigId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Session-only API key is required")));

        // Supplying SESSION_ONLY key in memory succeeds and forwards prior 2 messages as context
        when(aiChatHttpExecutor.generateOpenAiCompatible(
                eq("Groq"),
                any(URI.class),
                eq("gsk-session-only-secret-5555"),
                eq("llama-3.3-70b-versatile"),
                argThat(msgs -> msgs.size() == 3
                        && "user".equals(msgs.get(0).role())
                        && "assistant".equals(msgs.get(1).role())
                        && "Give an example".equals(msgs.get(2).content()))
        )).thenReturn(new AiProvider.GenerationResult("Use @Service and constructor injection.", "llama-3.3-70b-versatile"));

        MvcResult secondTurn = mockMvc.perform(post("/api/v1/ai/conversations/" + convId + "/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "configurationId": "%s",
                                  "content": "Give an example",
                                  "sessionApiKey": "gsk-session-only-secret-5555"
                                }
                                """.formatted(sessionGroqConfigId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversation.providerId").value("GROQ"))
                .andExpect(jsonPath("$.conversation.messageCount").value(4))
                .andExpect(jsonPath("$.assistantMessage.content").value("Use @Service and constructor injection."))
                .andReturn();

        assertThat(secondTurn.getResponse().getContentAsString()).doesNotContain("gsk-session-only-secret-5555");

        // Verify session-only API key was never persisted in database
        AiProviderConfiguration groqConfig = configurationRepository.findById(UUID.fromString(sessionGroqConfigId))
                .orElseThrow();
        assertThat(groqConfig.getEncryptedApiKey()).isNull();
        assertThat(groqConfig.getEncryptionIv()).isNull();
        assertThat(groqConfig.getMaskedApiKey()).isNull();

        // Verify paginated message history order (ASC)
        mockMvc.perform(get("/api/v1/ai/conversations/" + convId + "/messages?page=0&size=10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.content[0].role").value("USER"))
                .andExpect(jsonPath("$.content[1].role").value("ASSISTANT"))
                .andExpect(jsonPath("$.content[2].role").value("USER"))
                .andExpect(jsonPath("$.content[3].role").value("ASSISTANT"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void streamsAssistantResponseOverSseAndPersistsCompletedMessage() throws Exception {
        String token = registerAndLogin("Streamer", "stream@example.com", "StrongPassword123");
        String geminiConfigId = createProviderConfig(
                token, "GEMINI", "gemini-2.5-flash", "SAVED", "AIzaSavedSecretKey9876", null
        );
        String convId = createConversation(token, geminiConfigId, "Stream Test");

        doAnswer(invocation -> {
            Consumer<String> onDelta = invocation.getArgument(6);
            Runnable onComplete = invocation.getArgument(7);
            onDelta.accept("Hello ");
            onDelta.accept("from Gemini!");
            onComplete.run();
            return null;
        }).when(aiChatHttpExecutor).streamGemini(
                eq("Google Gemini"),
                any(URI.class),
                any(URI.class),
                eq("AIzaSavedSecretKey9876"),
                eq("gemini-2.5-flash"),
                anyList(),
                any(),
                any(),
                any()
        );

        MvcResult asyncResult = mockMvc.perform(post("/api/v1/ai/conversations/" + convId + "/messages/stream")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Say hi\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        MvcResult completed = mockMvc.perform(asyncDispatch(asyncResult))
                .andExpect(status().isOk())
                .andReturn();

        String sseBody = completed.getResponse().getContentAsString();
        assertThat(sseBody).contains("event:start");
        assertThat(sseBody).contains("event:delta");
        assertThat(sseBody).contains("Hello ");
        assertThat(sseBody).contains("from Gemini!");
        assertThat(sseBody).contains("event:done");
        assertThat(sseBody).doesNotContain("AIzaSavedSecretKey9876");

        List<AiMessage> persisted = messageRepository
                .findByConversationIdOrderByCreatedAtAsc(UUID.fromString(convId), org.springframework.data.domain.PageRequest.of(0, 10))
                .getContent();
        assertThat(persisted).hasSize(2);
        assertThat(persisted.get(0).getRole()).isEqualTo(AiMessageRole.USER);
        assertThat(persisted.get(1).getRole()).isEqualTo(AiMessageRole.ASSISTANT);
        assertThat(persisted.get(1).getContent()).isEqualTo("Hello from Gemini!");
    }

    @Test
    @SuppressWarnings("unchecked")
    void preservesUserMessageOnProviderTimeoutAndRedactsLeakedKeyInStreamErrors() throws Exception {
        String token = registerAndLogin("Resilient", "resilient@example.com", "StrongPassword123");
        String geminiConfigId = createProviderConfig(
                token, "GEMINI", "gemini-2.5-flash", "SESSION_ONLY", null, null
        );
        String convId = createConversation(token, geminiConfigId, "Failure Handling");

        when(aiChatHttpExecutor.generateGemini(
                eq("Google Gemini"),
                any(URI.class),
                eq("AIzaTempSessionKey4321"),
                eq("gemini-2.5-flash"),
                anyList()
        )).thenThrow(new ExternalServiceException(HttpStatus.GATEWAY_TIMEOUT, "Google Gemini timed out."));

        mockMvc.perform(post("/api/v1/ai/conversations/" + convId + "/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "content": "First question preserved on timeout",
                                  "sessionApiKey": "AIzaTempSessionKey4321"
                                }
                                """))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.message").value("Google Gemini timed out."));

        // User prompt must remain saved even though the provider timed out
        mockMvc.perform(get("/api/v1/ai/conversations/" + convId + "/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].content").value("First question preserved on timeout"));

        // Streaming failure containing raw session key must be redacted in SSE error payload
        doAnswer(invocation -> {
            Consumer<Throwable> onError = invocation.getArgument(8);
            onError.accept(new ExternalServiceException(
                    HttpStatus.UNAUTHORIZED,
                    "Rejected key AIzaTempSessionKey4321 at upstream"
            ));
            return null;
        }).when(aiChatHttpExecutor).streamGemini(
                eq("Google Gemini"),
                any(URI.class),
                any(URI.class),
                eq("AIzaTempSessionKey4321"),
                eq("gemini-2.5-flash"),
                anyList(),
                any(),
                any(),
                any()
        );

        MvcResult asyncErrResult = mockMvc.perform(post("/api/v1/ai/conversations/" + convId + "/messages/stream")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "content": "Second question preserved on stream failure",
                                  "sessionApiKey": "AIzaTempSessionKey4321"
                                }
                                """))
                .andExpect(request().asyncStarted())
                .andReturn();

        MvcResult completedErr = mockMvc.perform(asyncDispatch(asyncErrResult))
                .andExpect(status().isOk())
                .andReturn();

        String errBody = completedErr.getResponse().getContentAsString();
        assertThat(errBody).contains("event:error");
        assertThat(errBody).contains("[REDACTED]");
        assertThat(errBody).doesNotContain("AIzaTempSessionKey4321");
    }

    private String createProviderConfig(
            String token,
            String providerId,
            String modelId,
            String credentialMode,
            String apiKey,
            String customBaseUrl
    ) throws Exception {
        String apiKeyJson = apiKey != null ? "\"" + apiKey + "\"" : "null";
        String customUrlJson = customBaseUrl != null ? "\"" + customBaseUrl + "\"" : "null";
        MvcResult result = mockMvc.perform(post("/api/v1/ai/configurations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "providerId": "%s",
                                  "selectedModelId": "%s",
                                  "credentialMode": "%s",
                                  "apiKey": %s,
                                  "customBaseUrl": %s
                                }
                                """.formatted(providerId, modelId, credentialMode, apiKeyJson, customUrlJson)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String createConversation(String token, String configurationId, String title) throws Exception {
        String titleJson = title != null ? "\"" + title + "\"" : "null";
        MvcResult result = mockMvc.perform(post("/api/v1/ai/conversations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "configurationId": "%s",
                                  "title": %s
                                }
                                """.formatted(configurationId, titleJson)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String registerAndLogin(String name, String email, String password) throws Exception {
        MvcResult step1 = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(name, email, password)))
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

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }
}
