package com.codeatlas.dto;

import com.codeatlas.entity.AnalyzedJavaFile;

import java.util.UUID;

/**
 * Per-file Java analysis metadata DTO.
 */
public record AnalyzedJavaFileResponse(
        UUID id,
        UUID repositoryFileId,
        String filePath,
        String fileName,
        String packageName,
        int lineCount,
        int classCount,
        int interfaceCount,
        int enumCount,
        int recordCount,
        int methodCount,
        int constructorCount,
        int fieldCount,
        String importsSummary,
        String parsingStatus,
        String parsingError
) {
    public static AnalyzedJavaFileResponse from(AnalyzedJavaFile file) {
        return new AnalyzedJavaFileResponse(
                file.getId(),
                file.getRepositoryFileId(),
                file.getFilePath(),
                file.getFileName(),
                file.getPackageName(),
                file.getLineCount(),
                file.getClassCount(),
                file.getInterfaceCount(),
                file.getEnumCount(),
                file.getRecordCount(),
                file.getMethodCount(),
                file.getConstructorCount(),
                file.getFieldCount(),
                file.getImportsSummary(),
                file.getParsingStatus().name(),
                file.getParsingError()
        );
    }
}

