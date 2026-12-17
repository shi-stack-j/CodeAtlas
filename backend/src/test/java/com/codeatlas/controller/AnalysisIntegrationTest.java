package com.codeatlas.controller;

import com.codeatlas.analysis.JavaSourceAnalyzer;
import com.codeatlas.entity.*;
import com.codeatlas.repository.*;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class AnalysisIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private CodeRepositoryRepository codeRepositoryRepository;

    @Autowired
    private RepositoryFileRepository repositoryFileRepository;

    @Autowired
    private AnalysisRunRepository analysisRunRepository;

    @MockitoSpyBean
    private JavaSourceAnalyzer javaSourceAnalyzer;

    @MockitoBean
    private OtpEmailSender otpEmailSender;

    @Autowired
    private EmailOtpChallengeRepository otpChallengeRepository;

    @Autowired
    private EmailOtpDailyQuotaRepository otpDailyQuotaRepository;

    @BeforeEach
    void cleanDatabase() {
        reset(otpEmailSender);
        analysisRunRepository.deleteAll();
        repositoryFileRepository.deleteAll();
        codeRepositoryRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        otpChallengeRepository.deleteAll();
        otpDailyQuotaRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void fullAnalysisWorkflowPersistsFilesSymbolsRelationshipsAndAllowsReanalysis() throws Exception {
        String aliceToken = registerAndLogin("Alice", "alice.analysis@example.com", "StrongPassword123");
        CodeRepository repo = createConnectedRepoForEmail("alice.analysis@example.com", "acme/orders");

        saveJavaFile(repo, "src/main/java/com/acme/Order.java", """
                package com.acme;
                public record Order(String id) {}
                """);
        saveJavaFile(repo, "src/main/java/com/acme/OrderService.java", """
                package com.acme;
                import org.springframework.stereotype.Service;
                @Service
                public class OrderService {
                    private final Order latest = new Order("1");
                    public Order getLatest() { return latest; }
                }
                """);

        MvcResult startRes = mockMvc.perform(post("/api/v1/repositories/" + repo.getId() + "/analyze")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();

        String analysisId = objectMapper.readTree(startRes.getResponse().getContentAsString())
                .get("id").asText();

        JsonNode completed = awaitAnalysisTerminalStatus(aliceToken, repo.getId(), analysisId);
        assertThat(completed.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(completed.get("totalJavaFiles").asInt()).isEqualTo(2);
        assertThat(completed.get("parsedFiles").asInt()).isEqualTo(2);
        assertThat(completed.get("failedFiles").asInt()).isZero();
        assertThat(completed.get("totalClasses").asInt()).isEqualTo(1);
        assertThat(completed.get("totalRecords").asInt()).isEqualTo(1);
        assertThat(completed.get("totalMethods").asInt()).isEqualTo(1);
        assertThat(completed.get("totalFields").asInt()).isEqualTo(1);

        // Latest analysis endpoint
        mockMvc.perform(get("/api/v1/repositories/" + repo.getId() + "/analysis")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(analysisId));

        // Analyzed files endpoint
        mockMvc.perform(get("/api/v1/repositories/" + repo.getId() + "/analysis/" + analysisId + "/files")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // Symbols filtering endpoint
        mockMvc.perform(get("/api/v1/repositories/" + repo.getId() + "/analysis/" + analysisId + "/symbols")
                        .param("symbolType", "CLASS")
                        .param("query", "OrderService")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].springAnnotations").value("@Service"));

        // Relationships endpoint
        mockMvc.perform(get("/api/v1/repositories/" + repo.getId() + "/analysis/" + analysisId + "/relationships")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").isNotEmpty());

        // Re-analysis of completed repository creates a new run
        MvcResult reanalyzeRes = mockMvc.perform(post("/api/v1/repositories/" + repo.getId() + "/analyze")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isAccepted())
                .andReturn();

        String secondRunId = objectMapper.readTree(reanalyzeRes.getResponse().getContentAsString())
                .get("id").asText();
        assertThat(secondRunId).isNotEqualTo(analysisId);
        awaitAnalysisTerminalStatus(aliceToken, repo.getId(), secondRunId);
    }

    @Test
    void partialFailureSetsCompletedWithErrorsAndRejectsConcurrentDuplicateAndIdorAccess() throws Exception {
        String aliceToken = registerAndLogin("Alice", "alice.idor@example.com", "StrongPassword123");
        String bobToken = registerAndLogin("Bob", "bob.idor@example.com", "StrongPassword123");
        CodeRepository repo = createConnectedRepoForEmail("alice.idor@example.com", "acme/mixed");

        saveJavaFile(repo, "src/main/java/com/acme/Valid.java", "package com.acme; public class Valid {}");
        saveJavaFile(repo, "src/main/java/com/acme/Broken.java", "package com.acme; public class Broken {");

        CountDownLatch analysisStarted = new CountDownLatch(1);
        CountDownLatch allowProceed = new CountDownLatch(1);

        doAnswer(inv -> {
            analysisStarted.countDown();
            allowProceed.await(5, TimeUnit.SECONDS);
            return inv.callRealMethod();
        }).when(javaSourceAnalyzer).analyze(anyList());

        MvcResult startRes = mockMvc.perform(post("/api/v1/repositories/" + repo.getId() + "/analyze")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isAccepted())
                .andReturn();

        String analysisId = objectMapper.readTree(startRes.getResponse().getContentAsString())
                .get("id").asText();

        assertThat(analysisStarted.await(3, TimeUnit.SECONDS)).isTrue();

        // Duplicate concurrent analysis must return 409 Conflict
        mockMvc.perform(post("/api/v1/repositories/" + repo.getId() + "/analyze")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isConflict());

        // IDOR checks: Bob cannot trigger or read Alice's analysis
        mockMvc.perform(post("/api/v1/repositories/" + repo.getId() + "/analyze")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/repositories/" + repo.getId() + "/analysis")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/repositories/" + repo.getId() + "/analysis/" + analysisId + "/symbols")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isNotFound());

        // Unauthenticated request rejected
        mockMvc.perform(get("/api/v1/repositories/" + repo.getId() + "/analysis"))
                .andExpect(status().isUnauthorized());

        allowProceed.countDown();

        JsonNode finished = awaitAnalysisTerminalStatus(aliceToken, repo.getId(), analysisId);
        assertThat(finished.get("status").asText()).isEqualTo("COMPLETED_WITH_ERRORS");
        assertThat(finished.get("parsedFiles").asInt()).isEqualTo(1);
        assertThat(finished.get("failedFiles").asInt()).isEqualTo(1);
    }

    private JsonNode awaitAnalysisTerminalStatus(String token, UUID repoId, String analysisId) throws Exception {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            MvcResult res = mockMvc.perform(get("/api/v1/repositories/" + repoId + "/analysis/" + analysisId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
            String status = json.get("status").asText();
            if (!"PENDING".equals(status) && !"IN_PROGRESS".equals(status)) {
                return json;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("Analysis " + analysisId + " did not complete within 5s");
    }

    private CodeRepository createConnectedRepoForEmail(String email, String fullName) {
        User user = userRepository.findByEmail(email).orElseThrow();
        String[] parts = fullName.split("/");
        CodeRepository repo = new CodeRepository();
        repo.setUser(user);
        repo.setGithubRepoId(1001L);
        repo.setOwnerUsername(parts[0]);
        repo.setName(parts[1]);
        repo.setFullName(fullName);
        repo.setHtmlUrl("https://github.com/" + fullName);
        repo.setDefaultBranch("main");
        repo.setPrimaryLanguage("Java");
        repo.setVisibility("public");
        repo.setStatus(RepositoryStatus.CONNECTED);
        repo.setFileCount(2);
        repo.setLastSynchronizedAt(Instant.now());
        return codeRepositoryRepository.save(repo);
    }

    private void saveJavaFile(CodeRepository repo, String path, String content) {
        RepositoryFile file = new RepositoryFile();
        file.setRepository(repo);
        file.setFilePath(path);
        file.setFileName(path.substring(path.lastIndexOf('/') + 1));
        file.setFileExtension("java");
        file.setBlobSha("sha-" + path.hashCode());
        file.setFileSize(content.length());
        file.setDetectedLanguage("Java");
        file.setFileContent(content);
        repositoryFileRepository.save(file);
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

        return objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .get("accessToken").asText();
    }
}
