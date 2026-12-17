package com.codeatlas.service;

import com.codeatlas.cache.RepositoryReadCache;
import com.codeatlas.dto.ConnectRepositoryRequest;
import com.codeatlas.entity.CodeRepository;
import com.codeatlas.entity.RepositoryStatus;
import com.codeatlas.entity.User;
import com.codeatlas.exception.ExternalServiceException;
import com.codeatlas.repository.CodeRepositoryRepository;
import com.codeatlas.repository.RepositoryFileRepository;
import com.codeatlas.repository.UserRepository;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

import javax.net.ssl.SSLSocketFactory;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RepositoryLifecycleUnitTest {

    @Test
    void happyEyeballsFactoryFailsOverFromUnreachableAddressAndCachesHealthyIp() throws Exception {
        InetAddress unroutableTestNet = InetAddress.getByAddress("raw.test.local", new byte[]{(byte) 192, 0, 2, 1});
        InetAddress loopback = InetAddress.getByAddress("raw.test.local", new byte[]{127, 0, 0, 1});

        HappyEyeballsHttpRequestFactory factory = new HappyEyeballsHttpRequestFactory(
                3000,
                600,
                2000,
                (SSLSocketFactory) SSLSocketFactory.getDefault(),
                host -> new InetAddress[]{unroutableTestNet, loopback},
                Clock.fixed(Instant.parse("2026-12-17T12:00:00Z"), ZoneOffset.UTC)
        );

        try (ServerSocket listener = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))) {
            try (Socket connected = factory.connectWithFailover("raw.test.local", listener.getLocalPort(), 3000)) {
                assertThat(connected.isConnected()).isTrue();
                assertThat(connected.getInetAddress().getHostAddress()).isEqualTo("127.0.0.1");
            }

            // Exercise FailoverSslSocket lazy connect path with an unconnected FailoverSslSocket
            try (Socket rawSocket = factory.getSslSocketFactory().createSocket()) {
                rawSocket.connect(InetSocketAddress.createUnresolved("raw.test.local", listener.getLocalPort()), 2000);
                assertThat(rawSocket.isConnected()).isTrue();
            }
        }

        List<InetAddress> reordered = factory.orderCandidates("raw.test.local", new InetAddress[]{unroutableTestNet, loopback});
        assertThat(reordered.get(0).getHostAddress()).isEqualTo("127.0.0.1");
        assertThat(reordered.get(1).getHostAddress()).isEqualTo("192.0.2.1");
    }

    @Test
    void restGitHubClientFollowsZipballRedirectAndExtractsTargetTextFilesOnly() throws Exception {
        byte[] zipBytes = buildSampleZip(Map.of(
                "spring-projects-spring-petclinic-abc123/src/Main.java", "public class Main {}",
                "spring-projects-spring-petclinic-abc123/README.md", "# Demo",
                "spring-projects-spring-petclinic-abc123/logo.png", "ignored-binary"
        ));

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        String baseUrl = "http://127.0.0.1:" + port;

        server.createContext("/repos/acme/demo/zipball/main", exchange -> {
            exchange.getResponseHeaders().add("Location", baseUrl + "/codeload/acme-demo.zip");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        server.createContext("/codeload/acme-demo.zip", exchange -> {
            exchange.sendResponseHeaders(200, zipBytes.length);
            exchange.getResponseBody().write(zipBytes);
            exchange.close();
        });
        server.start();

        try {
            RestGitHubClient client = new RestGitHubClient(
                    RestClient.builder(),
                    baseUrl,
                    baseUrl,
                    "CODEATLAS-Test/1.0",
                    2000,
                    1000,
                    3000,
                    1024 * 1024
            );

            Optional<Map<String, String>> extracted = client.fetchRepositoryFilesArchive(
                    "acme", "demo", "main", Set.of("src/Main.java", "README.md"));

            assertThat(extracted).isPresent();
            assertThat(extracted.get())
                    .containsEntry("src/Main.java", "public class Main {}")
                    .containsEntry("README.md", "# Demo")
                    .doesNotContainKey("logo.png");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void connectRepositoryMarksFailedIfExecutorRejectsTask() {
        CodeRepositoryRepository repoRepository = mock(CodeRepositoryRepository.class);
        RepositoryFileRepository fileRepository = mock(RepositoryFileRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        GitHubClient gitHubClient = mock(GitHubClient.class);
        RepositoryIngestionWorker worker = mock(RepositoryIngestionWorker.class);
        RepositoryReadCache readCache = mock(RepositoryReadCache.class);

        UUID userId = UUID.randomUUID();
        UUID repoId = UUID.randomUUID();
        User user = new User();
        user.setId(userId);

        when(repoRepository.findByUserIdAndFullNameIgnoreCase(userId, "acme/busy")).thenReturn(Optional.empty());
        when(gitHubClient.fetchRepositoryMetadata("acme", "busy"))
                .thenReturn(new GitHubClient.GitHubRepositoryMetadata(
                        42L, "busy", "acme/busy", "acme", "Busy", "https://github.com/acme/busy",
                        "main", "Java", 1, 0, false, "public", Instant.now()
                ));
        when(userRepository.existsById(userId)).thenReturn(true);
        when(userRepository.getReferenceById(userId)).thenReturn(user);
        when(repoRepository.saveAndFlush(any(CodeRepository.class))).thenAnswer(inv -> {
            CodeRepository saved = inv.getArgument(0);
            saved.setId(repoId);
            return saved;
        });

        doThrow(new TaskRejectedException("Queue full"))
                .when(worker).ingestAsync(any(), anyString(), anyString(), anyString());

        PlatformTransactionManager noopTxManager = new PlatformTransactionManager() {
            @Override
            public TransactionStatus getTransaction(TransactionDefinition definition) {
                return new SimpleTransactionStatus();
            }

            @Override
            public void commit(TransactionStatus status) {
            }

            @Override
            public void rollback(TransactionStatus status) {
            }
        };

        RepositoryService service = new RepositoryService(
                repoRepository,
                fileRepository,
                userRepository,
                gitHubClient,
                worker,
                new TransactionTemplate(noopTxManager),
                readCache
        );

        assertThatThrownBy(() -> service.connectRepository(
                userId, new ConnectRepositoryRequest("https://github.com/acme/busy")))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessageContaining("temporarily busy");

        verify(worker).markFailed(any(), anyString());
    }

    private static byte[] buildSampleZip(Map<String, String> entries) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            for (Map.Entry<String, String> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }
}
