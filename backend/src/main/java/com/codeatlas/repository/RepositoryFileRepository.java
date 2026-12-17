package com.codeatlas.repository;

import com.codeatlas.dto.RepositoryFileDetailResponse;
import com.codeatlas.dto.RepositoryFileSummaryResponse;
import com.codeatlas.entity.RepositoryFile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RepositoryFileRepository extends JpaRepository<RepositoryFile, UUID> {

    @Query("""
            SELECT new com.codeatlas.dto.RepositoryFileSummaryResponse(
                f.id, f.filePath, f.fileName, f.fileExtension, f.detectedLanguage, f.fileSize, f.blobSha
            )
            FROM RepositoryFile f
            WHERE f.repository.id = :repositoryId
            ORDER BY f.filePath ASC
            """)
    Page<RepositoryFileSummaryResponse> findFileSummariesByRepositoryId(
            @Param("repositoryId") UUID repositoryId,
            Pageable pageable
    );

    @Query("""
            SELECT new com.codeatlas.dto.RepositoryFileSummaryResponse(
                f.id, f.filePath, f.fileName, f.fileExtension, f.detectedLanguage, f.fileSize, f.blobSha
            )
            FROM RepositoryFile f
            WHERE f.repository.id = :repositoryId
            ORDER BY f.filePath ASC
            """)
    List<RepositoryFileSummaryResponse> findFileSummariesListByRepositoryId(
            @Param("repositoryId") UUID repositoryId,
            Pageable pageable
    );

    @Query("""
            SELECT new com.codeatlas.dto.RepositoryFileDetailResponse(
                f.id, f.repository.id, f.filePath, f.fileName, f.fileExtension,
                f.detectedLanguage, f.fileSize, f.blobSha, f.fileContent, f.createdAt, f.updatedAt
            )
            FROM RepositoryFile f
            WHERE f.id = :fileId
              AND f.repository.id = :repositoryId
              AND f.repository.user.id = :userId
            """)
    Optional<RepositoryFileDetailResponse> findOwnedFileDetail(
            @Param("fileId") UUID fileId,
            @Param("repositoryId") UUID repositoryId,
            @Param("userId") UUID userId
    );

    List<RepositoryFile> findAllByRepositoryIdAndFileExtensionIgnoreCaseOrderByFilePathAsc(
            UUID repositoryId,
            String fileExtension
    );

    Optional<RepositoryFile> findByIdAndRepositoryId(UUID id, UUID repositoryId);

    @Query("""
            SELECT f FROM RepositoryFile f
            WHERE f.repository.id = :repositoryId
              AND (
                LOWER(f.filePath) LIKE LOWER(CONCAT('%', :term, '%'))
                OR LOWER(f.fileName) LIKE LOWER(CONCAT('%', :term, '%'))
                OR LOWER(f.fileContent) LIKE LOWER(CONCAT('%', :term, '%'))
              )
            ORDER BY f.filePath ASC
            """)
    List<RepositoryFile> searchFilesByTermForRag(
            @Param("repositoryId") UUID repositoryId,
            @Param("term") String term,
            Pageable pageable
    );

    List<RepositoryFile> findAllByRepositoryIdAndIdIn(UUID repositoryId, Collection<UUID> ids);

    void deleteByRepositoryId(UUID repositoryId);

    long countByRepositoryId(UUID repositoryId);
}
