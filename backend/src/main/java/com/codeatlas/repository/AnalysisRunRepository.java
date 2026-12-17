package com.codeatlas.repository;

import com.codeatlas.entity.AnalysisRun;
import com.codeatlas.entity.AnalysisStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AnalysisRunRepository extends JpaRepository<AnalysisRun, UUID> {

    record LatestAnalysisStatusProjection(UUID repositoryId, AnalysisStatus status) {
    }

    Optional<AnalysisRun> findFirstByRepositoryIdOrderByStartedAtDesc(UUID repositoryId);

    Optional<AnalysisRun> findFirstByRepositoryIdAndRepositoryUserIdOrderByStartedAtDesc(
            UUID repositoryId,
            UUID userId
    );

    Optional<AnalysisRun> findFirstByRepositoryIdAndStatusInOrderByStartedAtDesc(
            UUID repositoryId,
            Collection<AnalysisStatus> statuses
    );

    Optional<AnalysisRun> findByIdAndRepositoryId(UUID id, UUID repositoryId);

    Optional<AnalysisRun> findByIdAndRepositoryIdAndRepositoryUserId(
            UUID id,
            UUID repositoryId,
            UUID userId
    );

    boolean existsByIdAndRepositoryIdAndRepositoryUserId(
            UUID id,
            UUID repositoryId,
            UUID userId
    );

    boolean existsByRepositoryIdAndStatusIn(UUID repositoryId, Collection<AnalysisStatus> statuses);

    @Query("""
            SELECT new com.codeatlas.repository.AnalysisRunRepository$LatestAnalysisStatusProjection(
                r.repository.id, r.status
            )
            FROM AnalysisRun r
            WHERE r.repository.id IN :repositoryIds
              AND r.startedAt = (
                SELECT MAX(r2.startedAt)
                FROM AnalysisRun r2
                WHERE r2.repository.id = r.repository.id
              )
            """)
    List<LatestAnalysisStatusProjection> findLatestStatusesForRepositories(
            @Param("repositoryIds") Collection<UUID> repositoryIds
    );
}
