package com.codeatlas.repository;

import com.codeatlas.entity.AnalyzedJavaFile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AnalyzedJavaFileRepository extends JpaRepository<AnalyzedJavaFile, UUID> {

    Page<AnalyzedJavaFile> findByAnalysisRunIdOrderByFilePathAsc(UUID analysisRunId, Pageable pageable);
}
