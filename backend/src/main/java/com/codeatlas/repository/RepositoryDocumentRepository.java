package com.codeatlas.repository;

import com.codeatlas.entity.DocumentationCategory;
import com.codeatlas.entity.RepositoryDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RepositoryDocumentRepository extends JpaRepository<RepositoryDocument, UUID> {

    List<RepositoryDocument> findAllByRepositoryIdAndUserIdOrderByUpdatedAtDesc(UUID repositoryId, UUID userId);

    Optional<RepositoryDocument> findByRepositoryIdAndUserIdAndCategory(
            UUID repositoryId,
            UUID userId,
            DocumentationCategory category
    );

    Optional<RepositoryDocument> findByIdAndRepositoryIdAndUserId(UUID id, UUID repositoryId, UUID userId);
}
