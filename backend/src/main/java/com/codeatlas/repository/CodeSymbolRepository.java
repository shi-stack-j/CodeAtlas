package com.codeatlas.repository;

import com.codeatlas.dto.CodeSymbolResponse;
import com.codeatlas.entity.CodeSymbol;
import com.codeatlas.entity.SymbolType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface CodeSymbolRepository extends JpaRepository<CodeSymbol, UUID> {

    @Query("""
            SELECT s FROM CodeSymbol s
            JOIN FETCH s.fileAnalysis fa
            WHERE s.analysisRun.id = :analysisRunId
              AND (
                LOWER(s.symbolName) LIKE LOWER(CONCAT('%', :term, '%'))
                OR LOWER(COALESCE(s.qualifiedName, '')) LIKE LOWER(CONCAT('%', :term, '%'))
                OR LOWER(COALESCE(s.annotations, '')) LIKE LOWER(CONCAT('%', :term, '%'))
                OR LOWER(COALESCE(s.springAnnotations, '')) LIKE LOWER(CONCAT('%', :term, '%'))
                OR LOWER(COALESCE(s.returnOrFieldType, '')) LIKE LOWER(CONCAT('%', :term, '%'))
                OR LOWER(COALESCE(fa.packageName, '')) LIKE LOWER(CONCAT('%', :term, '%'))
              )
            ORDER BY s.startLine ASC
            """)
    List<CodeSymbol> findMatchingSymbolsForRag(
            @Param("analysisRunId") UUID analysisRunId,
            @Param("term") String term,
            Pageable pageable
    );

    @Query("""
            SELECT s FROM CodeSymbol s
            JOIN FETCH s.fileAnalysis fa
            WHERE s.analysisRun.id = :analysisRunId
              AND s.symbolType IN (
                com.codeatlas.entity.SymbolType.CLASS,
                com.codeatlas.entity.SymbolType.INTERFACE,
                com.codeatlas.entity.SymbolType.ENUM,
                com.codeatlas.entity.SymbolType.RECORD,
                com.codeatlas.entity.SymbolType.ANNOTATION_TYPE
              )
              AND (LOWER(s.symbolName) = LOWER(:name) OR LOWER(COALESCE(s.qualifiedName, '')) = LOWER(:name))
            """)
    List<CodeSymbol> findTypeSymbolsByExactName(
            @Param("analysisRunId") UUID analysisRunId,
            @Param("name") String name,
            Pageable pageable
    );

    @Query(value = """
            SELECT new com.codeatlas.dto.CodeSymbolResponse(
                s.id,
                fa.id,
                fa.filePath,
                s.symbolName,
                s.qualifiedName,
                s.symbolType,
                s.modifiers,
                s.returnOrFieldType,
                s.parametersSummary,
                s.parentSymbolId,
                s.parentSymbolName,
                s.annotations,
                s.springAnnotations,
                s.startLine,
                s.endLine
            )
            FROM CodeSymbol s
            JOIN s.fileAnalysis fa
            WHERE s.analysisRun.id = :analysisRunId
              AND (:symbolType IS NULL OR s.symbolType = :symbolType)
              AND (:query IS NULL OR LOWER(s.symbolName) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR LOWER(COALESCE(s.qualifiedName, '')) LIKE LOWER(CONCAT('%', :query, '%')))
            ORDER BY fa.filePath ASC, s.startLine ASC, s.symbolName ASC
            """,
            countQuery = """
            SELECT COUNT(s.id)
            FROM CodeSymbol s
            WHERE s.analysisRun.id = :analysisRunId
              AND (:symbolType IS NULL OR s.symbolType = :symbolType)
              AND (:query IS NULL OR LOWER(s.symbolName) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR LOWER(COALESCE(s.qualifiedName, '')) LIKE LOWER(CONCAT('%', :query, '%')))
            """)
    Page<CodeSymbolResponse> searchSymbols(
            @Param("analysisRunId") UUID analysisRunId,
            @Param("symbolType") SymbolType symbolType,
            @Param("query") String query,
            Pageable pageable
    );

    @Query("""
            SELECT s FROM CodeSymbol s
            JOIN FETCH s.fileAnalysis fa
            WHERE s.analysisRun.id = :analysisRunId
            ORDER BY fa.filePath ASC, s.startLine ASC, s.symbolName ASC
            """)
    List<CodeSymbol> findSymbolsForDocumentation(
            @Param("analysisRunId") UUID analysisRunId,
            Pageable pageable
    );
}
