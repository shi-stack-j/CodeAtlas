package com.codeatlas.service;

import com.codeatlas.analysis.JavaSourceAnalyzer;
import com.codeatlas.entity.*;
import com.codeatlas.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.*;

/**
 * Executes asynchronous JavaParser static analysis on stored RepositoryFile records
 * without holding long-lived database transactions open during AST parsing.
 */
@Component
public class RepositoryAnalysisWorker {

    private static final Logger log = LoggerFactory.getLogger(RepositoryAnalysisWorker.class);

    private final AnalysisRunRepository analysisRunRepository;
    private final AnalyzedJavaFileRepository analyzedJavaFileRepository;
    private final CodeSymbolRepository codeSymbolRepository;
    private final CodeRelationshipRepository codeRelationshipRepository;
    private final RepositoryFileRepository repositoryFileRepository;
    private final JavaSourceAnalyzer javaSourceAnalyzer;
    private final TransactionTemplate transactionTemplate;

    public RepositoryAnalysisWorker(
            AnalysisRunRepository analysisRunRepository,
            AnalyzedJavaFileRepository analyzedJavaFileRepository,
            CodeSymbolRepository codeSymbolRepository,
            CodeRelationshipRepository codeRelationshipRepository,
            RepositoryFileRepository repositoryFileRepository,
            JavaSourceAnalyzer javaSourceAnalyzer,
            TransactionTemplate transactionTemplate
    ) {
        this.analysisRunRepository = analysisRunRepository;
        this.analyzedJavaFileRepository = analyzedJavaFileRepository;
        this.codeSymbolRepository = codeSymbolRepository;
        this.codeRelationshipRepository = codeRelationshipRepository;
        this.repositoryFileRepository = repositoryFileRepository;
        this.javaSourceAnalyzer = javaSourceAnalyzer;
        this.transactionTemplate = transactionTemplate;
    }

    @Async("codeAnalysisExecutor")
    public void analyzeAsync(UUID analysisRunId, UUID repositoryId) {
        try {
            // 1. Mark run IN_PROGRESS and read stored Java files in short transactions
            List<RepositoryFile> javaFiles = transactionTemplate.execute(status -> {
                AnalysisRun run = analysisRunRepository.findById(analysisRunId).orElse(null);
                if (run == null) {
                    return List.of();
                }
                run.setStatus(AnalysisStatus.IN_PROGRESS);
                analysisRunRepository.save(run);

                return repositoryFileRepository
                        .findAllByRepositoryIdAndFileExtensionIgnoreCaseOrderByFilePathAsc(repositoryId, "java");
            });

            if (javaFiles == null) {
                javaFiles = List.of();
            }

            // 2. Parse ASTs and extract structures outside of any database transaction
            JavaSourceAnalyzer.RepositoryAnalysisOutput output = javaSourceAnalyzer.analyze(javaFiles);

            // 3. Persist extracted files, symbols, relationships, and run statistics
            transactionTemplate.executeWithoutResult(status -> {
                AnalysisRun run = analysisRunRepository.findById(analysisRunId).orElse(null);
                if (run == null) {
                    return;
                }

                int parsedFiles = 0;
                int failedFiles = 0;
                int totalClasses = 0;
                int totalInterfaces = 0;
                int totalEnums = 0;
                int totalRecords = 0;
                int totalMethods = 0;
                int totalConstructors = 0;
                int totalFields = 0;

                List<AnalyzedJavaFile> persistedFiles = new ArrayList<>();
                Map<String, AnalyzedJavaFile> tempFileByPath = new HashMap<>();

                for (JavaSourceAnalyzer.AnalyzedFileResult fileResult : output.files()) {
                    AnalyzedJavaFile fileEntity = new AnalyzedJavaFile();
                    fileEntity.setAnalysisRun(run);
                    fileEntity.setRepositoryFileId(fileResult.repositoryFileId());
                    fileEntity.setFilePath(fileResult.filePath());
                    fileEntity.setFileName(fileResult.fileName());
                    fileEntity.setPackageName(fileResult.packageName());
                    fileEntity.setLineCount(fileResult.lineCount());
                    fileEntity.setClassCount(fileResult.classCount());
                    fileEntity.setInterfaceCount(fileResult.interfaceCount());
                    fileEntity.setEnumCount(fileResult.enumCount());
                    fileEntity.setRecordCount(fileResult.recordCount());
                    fileEntity.setMethodCount(fileResult.methodCount());
                    fileEntity.setConstructorCount(fileResult.constructorCount());
                    fileEntity.setFieldCount(fileResult.fieldCount());
                    fileEntity.setImportsSummary(fileResult.importsSummary());
                    fileEntity.setParsingStatus(fileResult.parsingStatus());
                    fileEntity.setParsingError(fileResult.parsingError());

                    persistedFiles.add(fileEntity);
                    tempFileByPath.put(fileResult.filePath(), fileEntity);

                    if (fileResult.parsingStatus() == ParsingStatus.PARSED) {
                        parsedFiles++;
                    } else {
                        failedFiles++;
                    }

                    totalClasses += fileResult.classCount();
                    totalInterfaces += fileResult.interfaceCount();
                    totalEnums += fileResult.enumCount();
                    totalRecords += fileResult.recordCount();
                    totalMethods += fileResult.methodCount();
                    totalConstructors += fileResult.constructorCount();
                    totalFields += fileResult.fieldCount();
                }

                if (!persistedFiles.isEmpty()) {
                    analyzedJavaFileRepository.saveAll(persistedFiles);
                }

                // Persist symbols in parent-before-child order so parent UUIDs resolve cleanly
                List<CodeSymbol> symbolEntities = new ArrayList<>();
                Map<String, UUID> tempIdToPersistedId = new HashMap<>();

                for (JavaSourceAnalyzer.AnalyzedFileResult fileResult : output.files()) {
                    AnalyzedJavaFile fileEntity = tempFileByPath.get(fileResult.filePath());
                    if (fileEntity == null) {
                        continue;
                    }
                    for (JavaSourceAnalyzer.ExtractedSymbol sym : fileResult.symbols()) {
                        CodeSymbol entity = new CodeSymbol();
                        entity.setAnalysisRun(run);
                        entity.setFileAnalysis(fileEntity);
                        entity.setSymbolName(sym.symbolName());
                        entity.setQualifiedName(sym.qualifiedName());
                        entity.setSymbolType(sym.symbolType());
                        entity.setModifiers(sym.modifiers());
                        entity.setReturnOrFieldType(sym.returnOrFieldType());
                        entity.setParametersSummary(sym.parametersSummary());
                        entity.setParentSymbolName(sym.parentSymbolName());
                        entity.setAnnotations(sym.annotations());
                        entity.setSpringAnnotations(sym.springAnnotations());
                        entity.setStartLine(sym.startLine());
                        entity.setEndLine(sym.endLine());

                        CodeSymbol savedSym = codeSymbolRepository.save(entity);
                        tempIdToPersistedId.put(sym.tempId(), savedSym.getId());
                        if (sym.parentTempId() != null) {
                            savedSym.setParentSymbolId(tempIdToPersistedId.get(sym.parentTempId()));
                            symbolEntities.add(savedSym);
                        }
                    }
                }

                if (!symbolEntities.isEmpty()) {
                    codeSymbolRepository.saveAll(symbolEntities);
                }

                List<CodeRelationship> relationshipEntities = output.relationships().stream()
                        .map(rel -> {
                            CodeRelationship entity = new CodeRelationship();
                            entity.setAnalysisRun(run);
                            entity.setSourceSymbol(rel.sourceSymbol());
                            entity.setTargetName(rel.targetName());
                            entity.setTargetQualifiedName(rel.targetQualifiedName());
                            entity.setRelationshipType(rel.relationshipType());
                            entity.setResolutionStatus(rel.resolutionStatus());
                            return entity;
                        })
                        .toList();

                if (!relationshipEntities.isEmpty()) {
                    codeRelationshipRepository.saveAll(relationshipEntities);
                }

                int totalJavaFiles = output.files().size();
                int totalTypes = totalClasses + totalInterfaces + totalEnums + totalRecords;

                run.setTotalJavaFiles(totalJavaFiles);
                run.setParsedFiles(parsedFiles);
                run.setFailedFiles(failedFiles);
                run.setTotalClasses(totalClasses);
                run.setTotalInterfaces(totalInterfaces);
                run.setTotalEnums(totalEnums);
                run.setTotalRecords(totalRecords);
                run.setTotalTypes(totalTypes);
                run.setTotalMethods(totalMethods);
                run.setTotalConstructors(totalConstructors);
                run.setTotalFields(totalFields);
                run.setCompletedAt(Instant.now());

                if (totalJavaFiles == 0) {
                    run.setStatus(AnalysisStatus.COMPLETED);
                    run.setErrorSummary("No Java source files (.java) were found in this repository.");
                } else if (failedFiles == 0) {
                    run.setStatus(AnalysisStatus.COMPLETED);
                    run.setErrorSummary(null);
                } else if (parsedFiles > 0) {
                    run.setStatus(AnalysisStatus.COMPLETED_WITH_ERRORS);
                    run.setErrorSummary(failedFiles + " of " + totalJavaFiles + " Java files could not be parsed.");
                } else {
                    run.setStatus(AnalysisStatus.FAILED);
                    run.setErrorSummary("All " + totalJavaFiles + " Java files failed syntax parsing.");
                }

                analysisRunRepository.save(run);
            });
        } catch (Exception ex) {
            log.error("Unexpected failure during code analysis for analysisRunId={}", analysisRunId, ex);
            transactionTemplate.executeWithoutResult(status ->
                    analysisRunRepository.findById(analysisRunId).ifPresent(run -> {
                        run.setStatus(AnalysisStatus.FAILED);
                        run.setCompletedAt(Instant.now());
                        run.setErrorSummary("Analysis failed due to an unexpected internal error.");
                        analysisRunRepository.save(run);
                    })
            );
        }
    }
}
