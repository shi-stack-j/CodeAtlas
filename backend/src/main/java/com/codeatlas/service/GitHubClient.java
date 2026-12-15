package com.codeatlas.service;

import java.time.Instant;
import java.util.List;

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
}
