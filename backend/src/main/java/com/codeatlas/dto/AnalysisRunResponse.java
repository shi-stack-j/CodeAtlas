package com.codeatlas.dto;

import com.codeatlas.entity.AnalysisRun;

import java.time.Instant;
import java.util.UUID;

/**
 * Summary and statistics of a repository JavaParser analysis run.
 */
public record AnalysisRunResponse(
        UUID id,
        UUID repositoryId,
        String status,
        int totalJavaFiles,
        int parsedFiles,
        int failedFiles,
        int totalClasses,
        int totalInterfaces,
        int totalEnums,
        int totalRecords,
        int totalTypes,
        int totalMethods,
        int totalConstructors,
        int totalFields,
        Instant startedAt,
        Instant completedAt,
        String errorSummary
) {
    public static AnalysisRunResponse from(AnalysisRun run) {
        return new AnalysisRunResponse(
                run.getId(),
                run.getRepository().getId(),
                run.getStatus().name(),
                run.getTotalJavaFiles(),
                run.getParsedFiles(),
                run.getFailedFiles(),
                run.getTotalClasses(),
                run.getTotalInterfaces(),
                run.getTotalEnums(),
                run.getTotalRecords(),
                run.getTotalTypes(),
                run.getTotalMethods(),
                run.getTotalConstructors(),
                run.getTotalFields(),
                run.getStartedAt(),
                run.getCompletedAt(),
                run.getErrorSummary()
        );
    }
}

