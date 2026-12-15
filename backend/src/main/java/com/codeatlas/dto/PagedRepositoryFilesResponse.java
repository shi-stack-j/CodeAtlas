package com.codeatlas.dto;

import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Paginated response wrapper for repository file listings.
 */
public record PagedRepositoryFilesResponse(
        List<RepositoryFileSummaryResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext,
        boolean hasPrevious
) {
    public static PagedRepositoryFilesResponse from(Page<RepositoryFileSummaryResponse> page) {
        return new PagedRepositoryFilesResponse(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.hasNext(),
                page.hasPrevious()
        );
    }
}
