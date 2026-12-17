package com.codeatlas.repository;

import com.codeatlas.entity.CodeRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CodeRepositoryRepository extends JpaRepository<CodeRepository, UUID> {

    record RepoNameProjection(UUID id, String fullName) {
    }

    List<CodeRepository> findAllByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<CodeRepository> findByIdAndUserId(UUID id, UUID userId);

    Optional<CodeRepository> findByUserIdAndFullNameIgnoreCase(UUID userId, String fullName);

    boolean existsByIdAndUserId(UUID id, UUID userId);

    boolean existsByUserIdAndFullNameIgnoreCase(UUID userId, String fullName);

    @Query("""
            SELECT new com.codeatlas.repository.CodeRepositoryRepository$RepoNameProjection(r.id, r.fullName)
            FROM CodeRepository r
            WHERE r.user.id = :userId
            """)
    List<RepoNameProjection> findRepoNamesByUserId(@Param("userId") UUID userId);
}
