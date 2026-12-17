package com.codeatlas.controller;

import com.codeatlas.entity.OtpPurpose;
import com.codeatlas.entity.RepositoryFile;
import com.codeatlas.exception.ExternalServiceException;
import com.codeatlas.exception.ResourceNotFoundException;
import com.codeatlas.repository.CodeRepositoryRepository;
import com.codeatlas.repository.EmailOtpChallengeRepository;
import com.codeatlas.repository.EmailOtpDailyQuotaRepository;
import com.codeatlas.repository.RefreshTokenRepository;
import com.codeatlas.repository.RepositoryFileRepository;
import com.codeatlas.repository.UserRepository;
import com.codeatlas.service.GitHubClient;
import com.codeatlas.service.GitHubClient.GitHubRepositoryMetadata;
import com.codeatlas.service.GitHubClient.GitHubTreeEntry;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class RepositoryIntegrationTest {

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

    @MockitoBean
    private GitHubClient gitHubClient;

    @MockitoBean
    private OtpEmailSender otpEmailSender;

    @Autowired
    private EmailOtpChallengeRepository otpChallengeRepository;

    @Autowired
    private EmailOtpDailyQuotaRepository otpDailyQuotaRepository;

    @BeforeEach
    void cleanDatabase() {
        reset(otpEmailSender);
        repositoryFileRepository.deleteAll();
        codeRepositoryRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        otpChallengeRepository.deleteAll();
        otpDailyQuotaRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/repositories"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/repositories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://github.com/spring-projects/spring-petclinic\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void slowGitHubIngestionReturnsProcessingImmediatelyThenTransitionsToConnectedAndRejectsDuplicates() throws Exception {
        String token = registerAndLogin("Alice", "alice@example.com", "StrongPassword123");

        CountDownLatch treeStarted = new CountDownLatch(1);
        CountDownLatch allowTreeFinish = new CountDownLatch(1);

        when(gitHubClient.fetchRepositoryMetadata("spring-projects", "spring-petclinic"))
                .thenReturn(new GitHubRepositoryMetadata(
                        123456L,
                        "spring-petclinic",
                        "spring-projects/spring-petclinic",
                        "spring-projects",
                        "A sample Spring Boot application",
                        "https://github.com/spring-projects/spring-petclinic",
                        "main",
                        "Java",
                        7500,
                        23000,
                        false,
                        "public",
                        Instant.now()
                ));

        when(gitHubClient.fetchRecursiveTree("spring-projects", "spring-petclinic", "main"))
                .thenAnswer(inv -> {
                    treeStarted.countDown();
                    allowTreeFinish.await(5, TimeUnit.SECONDS);
                    return List.of(
                            new GitHubTreeEntry("pom.xml", "blob", "sha1", 1200),
                            new GitHubTreeEntry("src/main/java/PetClinicApplication.java", "blob", "sha2", 640),
                            new GitHubTreeEntry("README.md", "blob", "sha3", 900),
                            new GitHubTreeEntry(".env", "blob", "sha4", 100),
                            new GitHubTreeEntry("node_modules/pkg/index.js", "blob", "sha5", 300),
                            new GitHubTreeEntry("target/app.jar", "blob", "sha6", 5000),
                            new GitHubTreeEntry("docs/logo.png", "blob", "sha7", 2048),
                            new GitHubTreeEntry("src/Huge.java", "blob", "sha8", 300 * 1024L)
                    );
                });

        when(gitHubClient.fetchFileContent("spring-projects", "spring-petclinic", "main", "pom.xml"))
                .thenReturn("<project><artifactId>spring-petclinic</artifactId></project>");
        when(gitHubClient.fetchFileContent("spring-projects", "spring-petclinic", "main", "src/main/java/PetClinicApplication.java"))
                .thenReturn("package org.springframework.samples.petclinic; public class PetClinicApplication {}");
        when(gitHubClient.fetchFileContent("spring-projects", "spring-petclinic", "main", "README.md"))
                .thenReturn("# Spring PetClinic");

        MvcResult connectResult = mockMvc.perform(post("/api/v1/repositories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://github.com/spring-projects/spring-petclinic\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.name").value("spring-petclinic"))
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andExpect(jsonPath("$.fileCount").value(0))
                .andReturn();

        String repoId = objectMapper.readTree(connectResult.getResponse().getContentAsString())
                .get("id").asText();

        assertThat(treeStarted.await(3, TimeUnit.SECONDS)).isTrue();

        // Retrying while still PROCESSING returns the existing repository status without creating duplicates
        mockMvc.perform(post("/api/v1/repositories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://github.com/spring-projects/spring-petclinic\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.id").value(repoId))
                .andExpect(jsonPath("$.status").value("PROCESSING"));

        assertThat(codeRepositoryRepository.count()).isEqualTo(1);

        // Let slow ingestion complete
        allowTreeFinish.countDown();

        JsonNode completed = awaitRepositoryStatus(token, repoId, "CONNECTED");
        assertThat(completed.get("fileCount").asInt()).isEqualTo(3);
        verify(gitHubClient, times(1)).fetchRecursiveTree("spring-projects", "spring-petclinic", "main");

        // Duplicate connection after CONNECTED must also be rejected
        mockMvc.perform(post("/api/v1/repositories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://github.com/spring-projects/spring-petclinic\"}"))
                .andExpect(status().isConflict());

        // Paginated file listing omits fileContent
        MvcResult filesResult = mockMvc.perform(get("/api/v1/repositories/" + repoId + "/files?page=0&size=2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andReturn();

        JsonNode filesJson = objectMapper.readTree(filesResult.getResponse().getContentAsString());
        assertThat(filesJson.get("content").get(0).has("fileContent")).isFalse();

        String firstFileId = filesJson.get("content").get(0).get("id").asText();

        // Fetch single file content
        mockMvc.perform(get("/api/v1/repositories/" + repoId + "/files/" + firstFileId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstFileId))
                .andExpect(jsonPath("$.fileContent").isNotEmpty());
    }

    @Test
    void genuineIngestionFailureMarksRepositoryFailedWithUsefulMessage() throws Exception {
        String token = registerAndLogin("Fail User", "fail@example.com", "StrongPassword123");

        when(gitHubClient.fetchRepositoryMetadata("acme", "rate-limited"))
                .thenReturn(new GitHubRepositoryMetadata(
                        555L, "rate-limited", "acme/rate-limited", "acme", "Test repo",
                        "https://github.com/acme/rate-limited", "main", "Java",
                        5, 1, false, "public", Instant.now()
                ));

        when(gitHubClient.fetchRecursiveTree("acme", "rate-limited", "main"))
                .thenThrow(new ExternalServiceException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "GitHub API rate limit exceeded. Please wait before connecting another repository."
                ));

        MvcResult connectResult = mockMvc.perform(post("/api/v1/repositories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://github.com/acme/rate-limited\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andReturn();

        String repoId = objectMapper.readTree(connectResult.getResponse().getContentAsString())
                .get("id").asText();

        JsonNode failedRepo = awaitRepositoryStatus(token, repoId, "FAILED");
        assertThat(failedRepo.get("syncError").asText())
                .contains("GitHub API rate limit exceeded");
        assertThat(failedRepo.get("fileCount").asInt()).isZero();
    }

    @Test
    void enforcesTotalContentSizeLimitAndSkipsBinaryFiles() throws Exception {
        String token = registerAndLogin("Limit User", "limits@example.com", "StrongPassword123");

        when(gitHubClient.fetchRepositoryMetadata("acme", "large-repo"))
                .thenReturn(new GitHubRepositoryMetadata(
                        999L, "large-repo", "acme/large-repo", "acme", "Large repo",
                        "https://github.com/acme/large-repo", "main", "Java",
                        10, 2, false, "public", Instant.now()
                ));

        List<GitHubTreeEntry> entries = new ArrayList<>();
        for (int i = 0; i < 45; i++) {
            entries.add(new GitHubTreeEntry("src/File" + i + ".java", "blob", "sha-" + i, 240 * 1024L));
        }
        entries.add(new GitHubTreeEntry("src/BinaryTrap.java", "blob", "sha-bin", 100L));

        when(gitHubClient.fetchRecursiveTree("acme", "large-repo", "main")).thenReturn(entries);

        String largeJavaContent = "a".repeat(240 * 1024);
        when(gitHubClient.fetchFileContent(anyString(), anyString(), anyString(), anyString()))
                .thenAnswer(inv -> {
                    String path = inv.getArgument(3);
                    if (path.endsWith("BinaryTrap.java")) {
                        return "ELF\0\0\0binary";
                    }
                    return largeJavaContent;
                });

        MvcResult connectResult = mockMvc.perform(post("/api/v1/repositories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://github.com/acme/large-repo\"}"))
                .andExpect(status().isAccepted())
                .andReturn();

        String repoId = objectMapper.readTree(connectResult.getResponse().getContentAsString())
                .get("id").asText();

        JsonNode completed = awaitRepositoryStatus(token, repoId, "CONNECTED");
        assertThat(completed.get("fileCount").asInt()).isEqualTo(42);
    }

    @Test
    void rejectsInvalidUrlsNonExistentAndPrivateRepositories() throws Exception {
        String token = registerAndLogin("Validator", "validator@example.com", "StrongPassword123");

        mockMvc.perform(post("/api/v1/repositories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://gitlab.com/org/repo\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/repositories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://github.com/bad\"}"))
                .andExpect(status().isBadRequest());

        when(gitHubClient.fetchRepositoryMetadata("ghost", "missing"))
                .thenThrow(new ResourceNotFoundException("GitHub repository was not found or is private"));

        mockMvc.perform(post("/api/v1/repositories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://github.com/ghost/missing\"}"))
                .andExpect(status().isNotFound());

        when(gitHubClient.fetchRepositoryMetadata("acme", "secret-repo"))
                .thenReturn(new GitHubRepositoryMetadata(
                        77L, "secret-repo", "acme/secret-repo", "acme", null,
                        "https://github.com/acme/secret-repo", "main", "Java",
                        0, 0, true, "private", Instant.now()
                ));

        mockMvc.perform(post("/api/v1/repositories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://github.com/acme/secret-repo\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void enforcesOwnershipChecksAndCascadesDeletion() throws Exception {
        String aliceToken = registerAndLogin("Alice", "alice2@example.com", "StrongPassword123");
        String bobToken = registerAndLogin("Bob", "bob@example.com", "StrongPassword123");

        stubPublicPetclinicRepo();

        MvcResult aliceConnect = mockMvc.perform(post("/api/v1/repositories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://github.com/spring-projects/spring-petclinic\"}"))
                .andExpect(status().isAccepted())
                .andReturn();

        UUID aliceRepoId = UUID.fromString(objectMapper.readTree(aliceConnect.getResponse().getContentAsString())
                .get("id").asText());

        awaitRepositoryStatus(aliceToken, aliceRepoId.toString(), "CONNECTED");

        List<RepositoryFile> aliceFiles = repositoryFileRepository.findAll();
        assertThat(aliceFiles).hasSize(3);
        UUID aliceFileId = aliceFiles.get(0).getId();

        // Bob cannot view, list files, inspect file, or delete Alice's repository
        mockMvc.perform(get("/api/v1/repositories/" + aliceRepoId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/repositories/" + aliceRepoId + "/files")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/repositories/" + aliceRepoId + "/files/" + aliceFileId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/repositories/" + aliceRepoId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isNotFound());

        // Alice can delete her repository and its associated files cascade-delete
        mockMvc.perform(delete("/api/v1/repositories/" + aliceRepoId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Repository deleted successfully"));

        assertThat(codeRepositoryRepository.count()).isZero();
        assertThat(repositoryFileRepository.count()).isZero();
    }

    @Test
    void allFilesDownloadFailureMarksRepositoryFailedInsteadOfZeroFileConnected() throws Exception {
        String token = registerAndLogin("AllFail User", "allfail@example.com", "StrongPassword123");

        when(gitHubClient.fetchRepositoryMetadata("acme", "unreachable-raw"))
                .thenReturn(new GitHubRepositoryMetadata(
                        801L, "unreachable-raw", "acme/unreachable-raw", "acme", "Test repo",
                        "https://github.com/acme/unreachable-raw", "main", "Java",
                        1, 0, false, "public", Instant.now()
                ));
        when(gitHubClient.fetchRecursiveTree("acme", "unreachable-raw", "main"))
                .thenReturn(List.of(
                        new GitHubTreeEntry("pom.xml", "blob", "s1", 500),
                        new GitHubTreeEntry("src/Main.java", "blob", "s2", 400)
                ));
        when(gitHubClient.fetchFileContent(eq("acme"), eq("unreachable-raw"), eq("main"), anyString()))
                .thenReturn(null);

        MvcResult connectResult = mockMvc.perform(post("/api/v1/repositories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://github.com/acme/unreachable-raw\"}"))
                .andExpect(status().isAccepted())
                .andReturn();

        String repoId = objectMapper.readTree(connectResult.getResponse().getContentAsString()).get("id").asText();
        JsonNode failed = awaitRepositoryStatus(token, repoId, "FAILED");
        assertThat(failed.get("fileCount").asInt()).isZero();
        assertThat(failed.get("syncError").asText()).contains("none could be downloaded");
    }

    @Test
    void partialDownloadFailurePersistsSucceededFilesAndRetryAfterFailureRecovers() throws Exception {
        String token = registerAndLogin("Partial User", "partial@example.com", "StrongPassword123");

        when(gitHubClient.fetchRepositoryMetadata("acme", "flaky-repo"))
                .thenReturn(new GitHubRepositoryMetadata(
                        802L, "flaky-repo", "acme/flaky-repo", "acme", "Flaky repo",
                        "https://github.com/acme/flaky-repo", "main", "Java",
                        3, 1, false, "public", Instant.now()
                ));

        // First attempt: tree call fails -> repository transitions to FAILED
        when(gitHubClient.fetchRecursiveTree("acme", "flaky-repo", "main"))
                .thenThrow(new ExternalServiceException(HttpStatus.GATEWAY_TIMEOUT, "Timed out retrieving tree"));

        MvcResult initialConnect = mockMvc.perform(post("/api/v1/repositories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://github.com/acme/flaky-repo\"}"))
                .andExpect(status().isAccepted())
                .andReturn();
        String repoId = objectMapper.readTree(initialConnect.getResponse().getContentAsString()).get("id").asText();
        awaitRepositoryStatus(token, repoId, "FAILED");

        // Retry same repository: now tree succeeds and 2 of 3 files download
        reset(gitHubClient);
        when(gitHubClient.fetchRepositoryMetadata("acme", "flaky-repo"))
                .thenReturn(new GitHubRepositoryMetadata(
                        802L, "flaky-repo", "acme/flaky-repo", "acme", "Flaky repo",
                        "https://github.com/acme/flaky-repo", "main", "Java",
                        3, 1, false, "public", Instant.now()
                ));
        when(gitHubClient.fetchRecursiveTree("acme", "flaky-repo", "main"))
                .thenReturn(List.of(
                        new GitHubTreeEntry("pom.xml", "blob", "s1", 300),
                        new GitHubTreeEntry("src/App.java", "blob", "s2", 400),
                        new GitHubTreeEntry("README.md", "blob", "s3", 200)
                ));
        when(gitHubClient.fetchFileContent("acme", "flaky-repo", "main", "pom.xml"))
                .thenReturn("<project/>");
        when(gitHubClient.fetchFileContent("acme", "flaky-repo", "main", "src/App.java"))
                .thenReturn("public class App {}");
        when(gitHubClient.fetchFileContent("acme", "flaky-repo", "main", "README.md"))
                .thenReturn(null);

        mockMvc.perform(post("/api/v1/repositories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://github.com/acme/flaky-repo\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.id").value(repoId))
                .andExpect(jsonPath("$.status").value("PROCESSING"));

        JsonNode recovered = awaitRepositoryStatus(token, repoId, "CONNECTED");
        assertThat(recovered.get("fileCount").asInt()).isEqualTo(2);
        assertThat(codeRepositoryRepository.count()).isEqualTo(1);
    }

    @Test
    void staleProcessingRepositoryIsResetAndArchiveFastPathSkipsRawPerFileRequests() throws Exception {
        String token = registerAndLogin("Archive User", "archive@example.com", "StrongPassword123");

        stubPublicPetclinicRepo();
        when(gitHubClient.fetchRepositoryFilesArchive(
                eq("spring-projects"), eq("spring-petclinic"), eq("main"), anySet()))
                .thenReturn(java.util.Optional.of(java.util.Map.of(
                        "pom.xml", "<project><artifactId>spring-petclinic</artifactId></project>",
                        "src/main/java/PetClinicApplication.java", "public class PetClinicApplication {}",
                        "README.md", "# Spring PetClinic"
                )));

        MvcResult first = mockMvc.perform(post("/api/v1/repositories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://github.com/spring-projects/spring-petclinic\"}"))
                .andExpect(status().isAccepted())
                .andReturn();
        String repoId = objectMapper.readTree(first.getResponse().getContentAsString()).get("id").asText();

        JsonNode completed = awaitRepositoryStatus(token, repoId, "CONNECTED");
        assertThat(completed.get("fileCount").asInt()).isEqualTo(3);
        verify(gitHubClient, never()).fetchFileContent(anyString(), anyString(), anyString(), anyString());

        // Simulate a stale orphaned PROCESSING state (older than 3 minutes with no active worker)
        var entity = codeRepositoryRepository.findById(UUID.fromString(repoId)).orElseThrow();
        entity.setStatus(com.codeatlas.entity.RepositoryStatus.PROCESSING);
        entity.setFileCount(0);
        entity.setLastSynchronizedAt(Instant.now().minusSeconds(300));
        codeRepositoryRepository.saveAndFlush(entity);

        mockMvc.perform(post("/api/v1/repositories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://github.com/spring-projects/spring-petclinic\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.id").value(repoId));

        JsonNode recovered = awaitRepositoryStatus(token, repoId, "CONNECTED");
        assertThat(recovered.get("fileCount").asInt()).isEqualTo(3);
    }

    private JsonNode awaitRepositoryStatus(String token, String repoId, String expectedStatus) throws Exception {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            MvcResult res = mockMvc.perform(get("/api/v1/repositories/" + repoId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
            if (expectedStatus.equals(json.get("status").asText())) {
                return json;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("Repository " + repoId + " did not reach status " + expectedStatus + " within 5s");
    }

    private void stubPublicPetclinicRepo() {
        when(gitHubClient.fetchRepositoryMetadata("spring-projects", "spring-petclinic"))
                .thenReturn(new GitHubRepositoryMetadata(
                        123456L,
                        "spring-petclinic",
                        "spring-projects/spring-petclinic",
                        "spring-projects",
                        "A sample Spring Boot application",
                        "https://github.com/spring-projects/spring-petclinic",
                        "main",
                        "Java",
                        7500,
                        23000,
                        false,
                        "public",
                        Instant.now()
                ));

        when(gitHubClient.fetchRecursiveTree("spring-projects", "spring-petclinic", "main"))
                .thenReturn(List.of(
                        new GitHubTreeEntry("pom.xml", "blob", "sha1", 1200),
                        new GitHubTreeEntry("src/main/java/PetClinicApplication.java", "blob", "sha2", 640),
                        new GitHubTreeEntry("README.md", "blob", "sha3", 900)
                ));

        when(gitHubClient.fetchFileContent("spring-projects", "spring-petclinic", "main", "pom.xml"))
                .thenReturn("<project><artifactId>spring-petclinic</artifactId></project>");
        when(gitHubClient.fetchFileContent("spring-projects", "spring-petclinic", "main", "src/main/java/PetClinicApplication.java"))
                .thenReturn("package org.springframework.samples.petclinic; public class PetClinicApplication {}");
        when(gitHubClient.fetchFileContent("spring-projects", "spring-petclinic", "main", "README.md"))
                .thenReturn("# Spring PetClinic");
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
