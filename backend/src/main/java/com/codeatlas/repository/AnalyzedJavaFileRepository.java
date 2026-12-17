package com.codeatlas.repository;

import com.codeatlas.entity.AnalyzedJavaFile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface AnalyzedJavaFileRepository extends JpaRepository<AnalyzedJavaFile, UUID> {

    Page<AnalyzedJavaFile> findByAnalysisRunIdOrderByFilePathAsc(UUID analysisRunId, Pageable pageable);

    @Query("SELECT f FROM AnalyzedJavaFile f WHERE f.analysisRun.id = :analysisRunId ORDER BY f.filePath ASC")
    List<AnalyzedJavaFile> findTopByAnalysisRunIdOrderByFilePathAsc(
            @Param("analysisRunId") UUID analysisRunId,
            Pageable pageable
    );
}
