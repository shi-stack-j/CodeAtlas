package com.codeatlas.dto;

import java.util.UUID;

/**
 * Lightweight file listing projection excluding source content.
 */
public record RepositoryFileSummaryResponse(
        UUID id,
        String filePath,
        String fileName,
        String fileExtension,
        String detectedLanguage,
        long fileSize,
        String blobSha
) {
}
