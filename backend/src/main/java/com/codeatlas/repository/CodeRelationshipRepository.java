package com.codeatlas.repository;

import com.codeatlas.entity.CodeRelationship;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface CodeRelationshipRepository extends JpaRepository<CodeRelationship, UUID> {

    Page<CodeRelationship> findByAnalysisRunIdOrderBySourceSymbolAscRelationshipTypeAscTargetNameAsc(
            UUID analysisRunId,
            Pageable pageable
    );

    @Query("""
            SELECT r FROM CodeRelationship r
            WHERE r.analysisRun.id = :analysisRunId
            ORDER BY r.sourceSymbol ASC, r.relationshipType ASC, r.targetName ASC
            """)
    List<CodeRelationship> findTopByAnalysisRunIdOrderBySourceSymbolAscRelationshipTypeAscTargetNameAsc(
            @Param("analysisRunId") UUID analysisRunId,
            Pageable pageable
    );

    @Query("""
            SELECT r FROM CodeRelationship r
            WHERE r.analysisRun.id = :analysisRunId
              AND (
                LOWER(r.sourceSymbol) LIKE LOWER(CONCAT('%', :term, '%'))
                OR LOWER(r.targetName) LIKE LOWER(CONCAT('%', :term, '%'))
                OR LOWER(COALESCE(r.targetQualifiedName, '')) LIKE LOWER(CONCAT('%', :term, '%'))
              )
            """)
    List<CodeRelationship> findMatchingRelationshipsForRag(
            @Param("analysisRunId") UUID analysisRunId,
            @Param("term") String term,
            Pageable pageable
    );
}
