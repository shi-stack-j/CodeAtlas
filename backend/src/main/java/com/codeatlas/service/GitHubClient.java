package com.codeatlas.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Abstraction for fetching public GitHub repository metadata, recursive git trees, and file contents.
 */
public interface GitHubClient {

    record GitHubRepositoryMetadata(
            long id,
            String name,
            String fullName,
            String ownerUsername,
            String description,
            String htmlUrl,
            String defaultBranch,
            String primaryLanguage,
            int starsCount,
            int forksCount,
            boolean isPrivate,
            String visibility,
            Instant pushedAt
    ) {
    }

    record GitHubTreeEntry(
            String path,
            String type,
            String sha,
            long size
    ) {
    }

    GitHubRepositoryMetadata fetchRepositoryMetadata(String owner, String repository);

    List<GitHubTreeEntry> fetchRecursiveTree(String owner, String repository, String branch);

    String fetchFileContent(String owner, String repository, String branch, String filePath);

    /**
     * Optional fast-path batch download (e.g. GitHub repository zipball archive) that returns
     * UTF-8 text content keyed by normalized repository path for {@code targetPaths}.
     * Returning {@link Optional#empty()} instructs callers to fall back to per-file fetching.
     */
    default Optional<Map<String, String>> fetchRepositoryFilesArchive(
            String owner,
            String repository,
            String branch,
            Set<String> targetPaths
    ) {
        return Optional.empty();
    }
}
