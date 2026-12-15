package com.codeatlas.dto;

import com.codeatlas.entity.RepositoryFile;

import java.time.Instant;
import java.util.UUID;

/**
 * Full source-code file detail returned when inspecting a single file.
 */
public record RepositoryFileDetailResponse(
        UUID id,
        UUID repositoryId,
        String filePath,
        String fileName,
        String fileExtension,
        String detectedLanguage,
        long fileSize,
        String blobSha,
        String fileContent,
        Instant createdAt,
        Instant updatedAt
) {
    public static RepositoryFileDetailResponse from(RepositoryFile file) {
        return new RepositoryFileDetailResponse(
                file.getId(),
                file.getRepository().getId(),
                file.getFilePath(),
                file.getFileName(),
                file.getFileExtension(),
                file.getDetectedLanguage(),
                file.getFileSize(),
                file.getBlobSha(),
                file.getFileContent(),
                file.getCreatedAt(),
                file.getUpdatedAt()
        );
    }
}
