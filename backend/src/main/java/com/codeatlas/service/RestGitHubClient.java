package com.codeatlas.service;

import com.codeatlas.exception.BadRequestException;
import com.codeatlas.exception.ExternalServiceException;
import com.codeatlas.exception.ResourceNotFoundException;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Spring RestClient implementation communicating strictly with api.github.com and raw.githubusercontent.com
 * (plus GitHub archive downloads via codeload.github.com) using Happy-Eyeballs multi-IP failover.
 */
@Component
public class RestGitHubClient implements GitHubClient {

    private static final Logger log = LoggerFactory.getLogger(RestGitHubClient.class);
    private static final int MAX_REDIRECTS = 3;
    private static final int ARCHIVE_READ_TIMEOUT_MS = 30_000;

    private final RestClient apiClient;
    private final RestClient rawClient;
    private final HappyEyeballsHttpRequestFactory requestFactory;
    private final String apiBaseUrl;
    private final String rawBaseUrl;
    private final String userAgent;
    private final long maxArchiveBytes;

    public RestGitHubClient(
            RestClient.Builder builder,
            @Value("${app.github.api-base-url:https://api.github.com}") String apiBaseUrl,
            @Value("${app.github.raw-base-url:https://raw.githubusercontent.com}") String rawBaseUrl,
            @Value("${app.github.user-agent:CODEATLAS-AI/0.3}") String userAgent,
            @Value("${app.github.connect-timeout-ms:10000}") int connectTimeoutMs,
            @Value("${app.github.per-address-timeout-ms:2500}") int perAddressTimeoutMs,
            @Value("${app.github.read-timeout-ms:15000}") int readTimeoutMs,
            @Value("${app.github.max-archive-bytes:33554432}") long maxArchiveBytes
    ) {
        this.requestFactory = new HappyEyeballsHttpRequestFactory(
                connectTimeoutMs,
                perAddressTimeoutMs,
                readTimeoutMs
        );
        this.apiBaseUrl = apiBaseUrl;
        this.rawBaseUrl = rawBaseUrl;
        this.userAgent = userAgent;
        this.maxArchiveBytes = maxArchiveBytes;

        this.apiClient = builder
                .requestFactory(this.requestFactory)
                .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
                .build();

        this.rawClient = builder
                .requestFactory(this.requestFactory)
                .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
                .build();
    }

    @Override
    public GitHubRepositoryMetadata fetchRepositoryMetadata(String owner, String repository) {
        URI uri = UriComponentsBuilder.fromUriString(apiBaseUrl)
                .pathSegment("repos", owner, repository)
                .build()
                .encode()
                .toUri();

        try {
            GitHubRepoApiResponse response = apiClient.get()
                    .uri(uri)
                    .retrieve()
                    .body(GitHubRepoApiResponse.class);

            if (response == null) {
                throw new ExternalServiceException(HttpStatus.BAD_GATEWAY, "Empty response from GitHub API");
            }

            return new GitHubRepositoryMetadata(
                    response.id(),
                    response.name(),
                    response.fullName(),
                    response.owner() != null ? response.owner().login() : owner,
                    response.description(),
                    response.htmlUrl(),
                    response.defaultBranch(),
                    response.language(),
                    response.stargazersCount(),
                    response.forksCount(),
                    response.isPrivate(),
                    response.visibility() != null ? response.visibility() : (response.isPrivate() ? "private" : "public"),
                    response.pushedAt()
            );
        } catch (RestClientResponseException ex) {
            throw translateGitHubHttpError(ex);
        } catch (ResourceAccessException ex) {
            log.warn("GitHub metadata fetch I/O failure repo={}/{} error={}", owner, repository, ex.getMessage());
            throw new ExternalServiceException(HttpStatus.GATEWAY_TIMEOUT, "Timed out communicating with GitHub API");
        }
    }

    @Override
    public List<GitHubTreeEntry> fetchRecursiveTree(String owner, String repository, String branch) {
        URI uri = UriComponentsBuilder.fromUriString(apiBaseUrl)
                .pathSegment("repos", owner, repository, "git", "trees", branch)
                .queryParam("recursive", "1")
                .build()
                .encode()
                .toUri();

        try {
            GitHubTreeApiResponse response = apiClient.get()
                    .uri(uri)
                    .retrieve()
                    .body(GitHubTreeApiResponse.class);

            if (response == null || response.tree() == null) {
                return List.of();
            }

            return response.tree().stream()
                    .map(item -> new GitHubTreeEntry(
                            item.path(),
                            item.type(),
                            item.sha(),
                            item.size() != null ? item.size() : 0L
                    ))
                    .toList();
        } catch (RestClientResponseException ex) {
            throw translateGitHubHttpError(ex);
        } catch (ResourceAccessException ex) {
            log.warn("GitHub recursive tree fetch I/O failure repo={}/{} branch={} error={}",
                    owner, repository, branch, ex.getMessage());
            throw new ExternalServiceException(HttpStatus.GATEWAY_TIMEOUT, "Timed out retrieving repository file tree from GitHub");
        }
    }

    @Override
    public String fetchFileContent(String owner, String repository, String branch, String filePath) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(rawBaseUrl)
                .pathSegment(owner, repository, branch);

        for (String segment : filePath.split("/")) {
            builder.pathSegment(segment);
        }

        URI uri = builder.build().encode().toUri();

        try {
            return rawClient.get()
                    .uri(uri)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode() == HttpStatus.TOO_MANY_REQUESTS) {
                throw new ExternalServiceException(HttpStatus.TOO_MANY_REQUESTS, "GitHub content rate limit exceeded. Please retry shortly.");
            }
            log.warn("GitHub raw fetch HTTP error repo={}/{} path={} status={}",
                    owner, repository, filePath, ex.getStatusCode().value());
            return null;
        } catch (ResourceAccessException ex) {
            log.warn("GitHub raw fetch I/O failure repo={}/{} path={} error={}",
                    owner, repository, filePath, ex.getMessage());
            return null;
        }
    }

    @Override
    public Optional<Map<String, String>> fetchRepositoryFilesArchive(
            String owner,
            String repository,
            String branch,
            Set<String> targetPaths
    ) {
        if (targetPaths == null || targetPaths.isEmpty()) {
            return Optional.of(Map.of());
        }

        long startNanos = System.nanoTime();
        URI currentUri = UriComponentsBuilder.fromUriString(apiBaseUrl)
                .pathSegment("repos", owner, repository, "zipball", branch)
                .build()
                .encode()
                .toUri();
        URI apiOrigin = URI.create(apiBaseUrl);

        try {
            for (int redirect = 0; redirect <= MAX_REDIRECTS; redirect++) {
                HttpURLConnection conn = requestFactory.openManagedConnection(
                        currentUri.toURL(), ARCHIVE_READ_TIMEOUT_MS);
                conn.setRequestProperty(HttpHeaders.USER_AGENT, userAgent);
                if (isSameHost(currentUri, apiOrigin)) {
                    conn.setRequestProperty(HttpHeaders.ACCEPT, "application/vnd.github+json");
                    conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
                }

                try {
                    int status = conn.getResponseCode();
                    if (status == HttpURLConnection.HTTP_MOVED_TEMP
                            || status == HttpURLConnection.HTTP_MOVED_PERM
                            || status == HttpURLConnection.HTTP_SEE_OTHER
                            || status == 307
                            || status == 308) {
                        String location = conn.getHeaderField("Location");
                        if (location == null || location.isBlank()) {
                            return Optional.empty();
                        }
                        URI nextUri = currentUri.resolve(location);
                        if (!isAllowedArchiveRedirect(nextUri, apiOrigin)) {
                            log.warn("Blocked unexpected archive redirect host={} repo={}/{}",
                                    nextUri.getHost(), owner, repository);
                            return Optional.empty();
                        }
                        currentUri = nextUri;
                        continue;
                    }

                    if (status == HttpStatus.TOO_MANY_REQUESTS.value()) {
                        throw new ExternalServiceException(
                                HttpStatus.TOO_MANY_REQUESTS,
                                "GitHub API rate limit exceeded. Please wait before connecting another repository."
                        );
                    }

                    if (status != HttpURLConnection.HTTP_OK) {
                        log.warn("GitHub archive download returned status={} repo={}/{} branch={}",
                                status, owner, repository, branch);
                        return Optional.empty();
                    }

                    long contentLength = conn.getContentLengthLong();
                    if (contentLength > maxArchiveBytes) {
                        log.info("GitHub archive exceeds size cap ({} > {} bytes), falling back to selective raw fetch repo={}/{}",
                                contentLength, maxArchiveBytes, owner, repository);
                        return Optional.empty();
                    }

                    try (InputStream rawStream = conn.getInputStream();
                         BoundedInputStream bounded = new BoundedInputStream(rawStream, maxArchiveBytes);
                         ZipInputStream zip = new ZipInputStream(bounded, StandardCharsets.UTF_8)) {

                        Map<String, String> extracted = extractTargetEntries(zip, targetPaths);
                        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
                        log.info("GitHub archive extracted repo={}/{} branch={} matchedFiles={}/{} archiveBytes={} elapsedMs={}",
                                owner, repository, branch, extracted.size(), targetPaths.size(),
                                bounded.bytesRead(), elapsedMs);
                        return Optional.of(extracted);
                    }
                } finally {
                    conn.disconnect();
                }
            }

            log.warn("GitHub archive exceeded max redirects repo={}/{}", owner, repository);
            return Optional.empty();
        } catch (ExternalServiceException ex) {
            throw ex;
        } catch (IOException ex) {
            long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
            log.warn("GitHub archive download failed repo={}/{} elapsedMs={} error={}; falling back to per-file fetch",
                    owner, repository, elapsedMs, ex.getMessage());
            return Optional.empty();
        }
    }

    private Map<String, String> extractTargetEntries(ZipInputStream zip, Set<String> targetPaths) throws IOException {
        Map<String, String> extracted = new LinkedHashMap<>();
        byte[] buffer = new byte[8192];
        ZipEntry entry;

        while ((entry = zip.getNextEntry()) != null) {
            try {
                if (entry.isDirectory()) {
                    continue;
                }
                String relativePath = stripArchiveRootFolder(entry.getName());
                if (relativePath == null || !targetPaths.contains(relativePath)) {
                    continue;
                }

                long declaredSize = entry.getSize();
                if (declaredSize > GitHubIngestionPolicy.MAX_FILE_SIZE_BYTES) {
                    continue;
                }

                ByteArrayOutputStream out = new ByteArrayOutputStream(
                        declaredSize > 0 ? (int) declaredSize : 2048);
                int read;
                boolean tooLarge = false;
                while ((read = zip.read(buffer)) != -1) {
                    if (out.size() + read > GitHubIngestionPolicy.MAX_FILE_SIZE_BYTES) {
                        tooLarge = true;
                        break;
                    }
                    out.write(buffer, 0, read);
                }

                if (!tooLarge && out.size() > 0) {
                    extracted.put(relativePath, out.toString(StandardCharsets.UTF_8));
                    if (extracted.size() >= targetPaths.size()) {
                        break;
                    }
                }
            } finally {
                zip.closeEntry();
            }
        }
        return extracted;
    }

    static String stripArchiveRootFolder(String zipEntryName) {
        if (zipEntryName == null || zipEntryName.isBlank()) {
            return null;
        }
        String normalized = zipEntryName.replace('\\', '/');
        int slash = normalized.indexOf('/');
        if (slash < 0 || slash + 1 >= normalized.length()) {
            return null;
        }
        return normalized.substring(slash + 1);
    }

    private static boolean isSameHost(URI a, URI b) {
        return a.getHost() != null
                && b.getHost() != null
                && a.getHost().equalsIgnoreCase(b.getHost())
                && a.getPort() == b.getPort();
    }

    private static boolean isAllowedArchiveRedirect(URI target, URI apiOrigin) {
        String host = target.getHost();
        if (host == null) {
            return false;
        }
        String lowerHost = host.toLowerCase(Locale.ROOT);
        if (isSameHost(target, apiOrigin)) {
            return true;
        }
        return "https".equalsIgnoreCase(target.getScheme())
                && (lowerHost.equals("github.com")
                || lowerHost.endsWith(".github.com")
                || lowerHost.endsWith(".githubusercontent.com"));
    }

    private RuntimeException translateGitHubHttpError(RestClientResponseException ex) {
        HttpStatusCode statusCode = ex.getStatusCode();
        HttpHeaders headers = ex.getResponseHeaders();

        if (statusCode == HttpStatus.NOT_FOUND) {
            return new ResourceNotFoundException("GitHub repository was not found or is private");
        }

        if (statusCode == HttpStatus.UNAUTHORIZED) {
            return new BadRequestException("Private repositories are not supported; only public GitHub repositories can be connected");
        }

        if (statusCode == HttpStatus.FORBIDDEN || statusCode == HttpStatus.TOO_MANY_REQUESTS) {
            String remaining = headers != null ? headers.getFirst("X-RateLimit-Remaining") : null;
            if ("0".equals(remaining) || statusCode == HttpStatus.TOO_MANY_REQUESTS) {
                return new ExternalServiceException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "GitHub API rate limit exceeded. Please wait before connecting another repository."
                );
            }
            return new BadRequestException("Repository is inaccessible or private on GitHub");
        }

        return new ExternalServiceException(HttpStatus.BAD_GATEWAY, "Failed to retrieve repository data from GitHub");
    }

    private static final class BoundedInputStream extends InputStream {

        private final InputStream delegate;
        private final long maxBytes;
        private long count;

        private BoundedInputStream(InputStream delegate, long maxBytes) {
            this.delegate = delegate;
            this.maxBytes = maxBytes;
        }

        @Override
        public int read() throws IOException {
            if (count >= maxBytes) {
                throw new IOException("GitHub archive stream exceeded max allowed size of " + maxBytes + " bytes");
            }
            int value = delegate.read();
            if (value != -1) {
                count++;
            }
            return value;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (count >= maxBytes) {
                throw new IOException("GitHub archive stream exceeded max allowed size of " + maxBytes + " bytes");
            }
            int allowed = (int) Math.min(len, maxBytes - count);
            int read = delegate.read(b, off, allowed);
            if (read > 0) {
                count += read;
            }
            return read;
        }

        long bytesRead() {
            return count;
        }
    }

    private record GitHubRepoOwner(String login) {
    }

    private record GitHubRepoApiResponse(
            long id,
            String name,
            @JsonProperty("full_name") String fullName,
            GitHubRepoOwner owner,
            String description,
            @JsonProperty("html_url") String htmlUrl,
            @JsonProperty("default_branch") String defaultBranch,
            String language,
            @JsonProperty("stargazers_count") int stargazersCount,
            @JsonProperty("forks_count") int forksCount,
            @JsonProperty("private") boolean isPrivate,
            String visibility,
            @JsonProperty("pushed_at") Instant pushedAt
    ) {
    }

    private record GitHubTreeItem(String path, String type, String sha, Long size) {
    }

    private record GitHubTreeApiResponse(List<GitHubTreeItem> tree) {
    }
}
