package com.codeatlas.dto;

import com.codeatlas.entity.CodeRepository;

import java.time.Instant;
import java.util.UUID;

/**
 * Public repository metadata DTO returned to authenticated owners.
 */
public record RepositoryResponse(
        UUID id,
        Long githubRepoId,
        String name,
        String fullName,
        String ownerUsername,
        String description,
        String htmlUrl,
        String defaultBranch,
        String primaryLanguage,
        int starsCount,
        int forksCount,
        String visibility,
        Instant lastPushedAt,
        String status,
        String syncError,
        int fileCount,
        Instant createdAt,
        Instant updatedAt,
        Instant lastSynchronizedAt
) {
    public static RepositoryResponse from(CodeRepository repo) {
        return new RepositoryResponse(
                repo.getId(),
                repo.getGithubRepoId(),
                repo.getName(),
                repo.getFullName(),
                repo.getOwnerUsername(),
                repo.getDescription(),
                repo.getHtmlUrl(),
                repo.getDefaultBranch(),
                repo.getPrimaryLanguage(),
                repo.getStarsCount(),
                repo.getForksCount(),
                repo.getVisibility(),
                repo.getLastPushedAt(),
                repo.getStatus().name(),
                repo.getSyncError(),
                repo.getFileCount(),
                repo.getCreatedAt(),
                repo.getUpdatedAt(),
                repo.getLastSynchronizedAt()
        );
    }
}
