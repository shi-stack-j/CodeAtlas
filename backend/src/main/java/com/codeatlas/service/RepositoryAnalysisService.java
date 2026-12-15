package com.codeatlas.service;

import com.codeatlas.dto.*;
import com.codeatlas.entity.*;
import com.codeatlas.exception.BadRequestException;
import com.codeatlas.exception.ConflictException;
import com.codeatlas.exception.ResourceNotFoundException;
import com.codeatlas.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Coordinates repository ownership verification, concurrent-analysis prevention,
 * and paginated access to JavaParser analysis outputs.
 */
@Service
public class RepositoryAnalysisService {

    private static final int MAX_PAGE_SIZE = 100;

    private final CodeRepositoryRepository repositoryRepository;
    private final AnalysisRunRepository analysisRunRepository;
    private final AnalyzedJavaFileRepository analyzedJavaFileRepository;
    private final CodeSymbolRepository codeSymbolRepository;
    private final CodeRelationshipRepository codeRelationshipRepository;
    private final RepositoryAnalysisWorker analysisWorker;
    private final TransactionTemplate transactionTemplate;

    public RepositoryAnalysisService(
            CodeRepositoryRepository repositoryRepository,
            AnalysisRunRepository analysisRunRepository,
            AnalyzedJavaFileRepository analyzedJavaFileRepository,
            CodeSymbolRepository codeSymbolRepository,
            CodeRelationshipRepository codeRelationshipRepository,
            RepositoryAnalysisWorker analysisWorker,
            TransactionTemplate transactionTemplate
    ) {
        this.repositoryRepository = repositoryRepository;
        this.analysisRunRepository = analysisRunRepository;
        this.analyzedJavaFileRepository = analyzedJavaFileRepository;
        this.codeSymbolRepository = codeSymbolRepository;
        this.codeRelationshipRepository = codeRelationshipRepository;
        this.analysisWorker = analysisWorker;
        this.transactionTemplate = transactionTemplate;
    }

    public AnalysisRunResponse startAnalysis(UUID userId, UUID repositoryId) {
        AnalysisRun createdRun = transactionTemplate.execute(status -> {
            CodeRepository repository = repositoryRepository.findByIdAndUserId(repositoryId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Repository was not found"));

            if (repository.getStatus() == RepositoryStatus.PROCESSING) {
                throw new ConflictException("Repository is still synchronizing from GitHub");
            }
            if (repository.getStatus() == RepositoryStatus.FAILED) {
                throw new BadRequestException("Cannot analyze a repository whose GitHub synchronization failed");
            }

            boolean alreadyRunning = analysisRunRepository.existsByRepositoryIdAndStatusIn(
                    repositoryId,
                    List.of(AnalysisStatus.PENDING, AnalysisStatus.IN_PROGRESS)
            );
            if (alreadyRunning) {
                throw new ConflictException("A code analysis run is already in progress for this repository");
            }

            AnalysisRun run = new AnalysisRun();
            run.setRepository(repository);
            run.setStatus(AnalysisStatus.PENDING);
            run.setStartedAt(Instant.now());
            return analysisRunRepository.save(run);
        });

        analysisWorker.analyzeAsync(createdRun.getId(), repositoryId);
        return AnalysisRunResponse.from(createdRun);
    }

    @Transactional(readOnly = true)
    public AnalysisRunResponse getLatestAnalysis(UUID userId, UUID repositoryId) {
        verifyRepositoryOwnership(userId, repositoryId);
        AnalysisRun run = analysisRunRepository.findFirstByRepositoryIdOrderByStartedAtDesc(repositoryId)
                .orElseThrow(() -> new ResourceNotFoundException("No code analysis run found for this repository"));
        return AnalysisRunResponse.from(run);
    }

    @Transactional(readOnly = true)
    public AnalysisRunResponse getAnalysis(UUID userId, UUID repositoryId, UUID analysisId) {
        verifyRepositoryOwnership(userId, repositoryId);
        AnalysisRun run = findOwnedAnalysisRun(repositoryId, analysisId);
        return AnalysisRunResponse.from(run);
    }

    @Transactional(readOnly = true)
    public PagedResponse<AnalyzedJavaFileResponse> listAnalyzedFiles(
            UUID userId,
            UUID repositoryId,
            UUID analysisId,
            int page,
            int size
    ) {
        verifyRepositoryOwnership(userId, repositoryId);
        findOwnedAnalysisRun(repositoryId, analysisId);

        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        Page<AnalyzedJavaFileResponse> result = analyzedJavaFileRepository
                .findByAnalysisRunIdOrderByFilePathAsc(analysisId, pageable)
                .map(AnalyzedJavaFileResponse::from);

        return PagedResponse.from(result);
    }

    @Transactional(readOnly = true)
    public PagedResponse<CodeSymbolResponse> listSymbols(
            UUID userId,
            UUID repositoryId,
            UUID analysisId,
            String symbolTypeParam,
            String query,
            int page,
            int size
    ) {
        verifyRepositoryOwnership(userId, repositoryId);
        findOwnedAnalysisRun(repositoryId, analysisId);

        SymbolType symbolType = parseSymbolType(symbolTypeParam);
        String normalizedQuery = (query == null || query.isBlank()) ? null : query.trim();

        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        Page<CodeSymbolResponse> result = codeSymbolRepository
                .searchSymbols(analysisId, symbolType, normalizedQuery, pageable)
                .map(CodeSymbolResponse::from);

        return PagedResponse.from(result);
    }

    @Transactional(readOnly = true)
    public PagedResponse<CodeRelationshipResponse> listRelationships(
            UUID userId,
            UUID repositoryId,
            UUID analysisId,
            int page,
            int size
    ) {
        verifyRepositoryOwnership(userId, repositoryId);
        findOwnedAnalysisRun(repositoryId, analysisId);

        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        Page<CodeRelationshipResponse> result = codeRelationshipRepository
                .findByAnalysisRunIdOrderBySourceSymbolAscRelationshipTypeAscTargetNameAsc(analysisId, pageable)
                .map(CodeRelationshipResponse::from);

        return PagedResponse.from(result);
    }

    private void verifyRepositoryOwnership(UUID userId, UUID repositoryId) {
        if (repositoryRepository.findByIdAndUserId(repositoryId, userId).isEmpty()) {
            throw new ResourceNotFoundException("Repository was not found");
        }
    }

    private AnalysisRun findOwnedAnalysisRun(UUID repositoryId, UUID analysisId) {
        return analysisRunRepository.findByIdAndRepositoryId(analysisId, repositoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Analysis run was not found"));
    }

    private static SymbolType parseSymbolType(String rawType) {
        if (rawType == null || rawType.isBlank()) {
            return null;
        }
        try {
            return SymbolType.valueOf(rawType.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Unsupported symbolType filter: " + rawType);
        }
    }

    private static int clampSize(int size) {
        return Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    }
}
