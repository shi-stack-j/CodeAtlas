package com.codeatlas.repository;

import com.codeatlas.entity.AnalysisRun;
import com.codeatlas.entity.AnalysisStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface AnalysisRunRepository extends JpaRepository<AnalysisRun, UUID> {

    Optional<AnalysisRun> findFirstByRepositoryIdOrderByStartedAtDesc(UUID repositoryId);

    Optional<AnalysisRun> findFirstByRepositoryIdAndStatusInOrderByStartedAtDesc(
            UUID repositoryId,
            Collection<AnalysisStatus> statuses
    );

    Optional<AnalysisRun> findByIdAndRepositoryId(UUID id, UUID repositoryId);

    boolean existsByRepositoryIdAndStatusIn(UUID repositoryId, Collection<AnalysisStatus> statuses);
}
