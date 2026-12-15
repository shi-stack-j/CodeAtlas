package com.codeatlas.service;

import com.codeatlas.exception.BadRequestException;
import com.codeatlas.exception.ExternalServiceException;
import com.codeatlas.exception.ResourceNotFoundException;
import com.fasterxml.jackson.annotation.JsonProperty;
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
import java.time.Instant;
import java.util.List;

/**
 * Spring RestClient implementation communicating strictly with api.github.com and raw.githubusercontent.com.
 */
@Component
public class RestGitHubClient implements GitHubClient {

    private final RestClient apiClient;
    private final RestClient rawClient;
    private final String apiBaseUrl;
    private final String rawBaseUrl;

    public RestGitHubClient(
            RestClient.Builder builder,
            @Value("${app.github.api-base-url:https://api.github.com}") String apiBaseUrl,
            @Value("${app.github.raw-base-url:https://raw.githubusercontent.com}") String rawBaseUrl,
            @Value("${app.github.user-agent:CODEATLAS-AI/0.3}") String userAgent,
            @Value("${app.github.connect-timeout-ms:10000}") int connectTimeoutMs,
            @Value("${app.github.read-timeout-ms:15000}") int readTimeoutMs
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeoutMs);
        requestFactory.setReadTimeout(readTimeoutMs);

        this.apiBaseUrl = apiBaseUrl;
        this.rawBaseUrl = rawBaseUrl;

        this.apiClient = builder
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
                .build();

        this.rawClient = builder
                .requestFactory(requestFactory)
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
            return null;
        } catch (ResourceAccessException ex) {
            return null;
        }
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

    private record GitHubTreeApiResponse(List<GitHubTreeItem> tree, boolean truncated) {
    }
}
