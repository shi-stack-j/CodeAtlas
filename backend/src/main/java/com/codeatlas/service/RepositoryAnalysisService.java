package com.codeatlas.service;

import com.codeatlas.cache.RepositoryReadCache;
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
import java.util.Optional;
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
    private final TransactionTemplate readOnlyTransactionTemplate;
    private final RepositoryReadCache repositoryReadCache;

    public RepositoryAnalysisService(
            CodeRepositoryRepository repositoryRepository,
            AnalysisRunRepository analysisRunRepository,
            AnalyzedJavaFileRepository analyzedJavaFileRepository,
            CodeSymbolRepository codeSymbolRepository,
            CodeRelationshipRepository codeRelationshipRepository,
            RepositoryAnalysisWorker analysisWorker,
            TransactionTemplate transactionTemplate,
            RepositoryReadCache repositoryReadCache
    ) {
        this.repositoryRepository = repositoryRepository;
        this.analysisRunRepository = analysisRunRepository;
        this.analyzedJavaFileRepository = analyzedJavaFileRepository;
        this.codeSymbolRepository = codeSymbolRepository;
        this.codeRelationshipRepository = codeRelationshipRepository;
        this.analysisWorker = analysisWorker;
        this.transactionTemplate = transactionTemplate;
        this.readOnlyTransactionTemplate = createReadOnlyTemplate(transactionTemplate);
        this.repositoryReadCache = repositoryReadCache;
    }

    private static TransactionTemplate createReadOnlyTemplate(TransactionTemplate base) {
        if (base != null && base.getTransactionManager() != null) {
            TransactionTemplate readOnly = new TransactionTemplate(base.getTransactionManager());
            readOnly.setReadOnly(true);
            return readOnly;
        }
        return base;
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

        repositoryReadCache.evictRepositoryAnalysis(repositoryId);
        analysisWorker.analyzeAsync(createdRun.getId(), repositoryId);
        return AnalysisRunResponse.from(createdRun);
    }

    public AnalysisRunResponse getLatestAnalysis(UUID userId, UUID repositoryId) {
        Optional<AnalysisRunResponse> cached = repositoryReadCache.getLatestAnalysis(userId, repositoryId);
        if (cached.isPresent()) {
            return cached.get();
        }
        AnalysisRunResponse response = readOnlyTransactionTemplate.execute(txStatus -> {
            AnalysisRun run = analysisRunRepository
                    .findFirstByRepositoryIdAndRepositoryUserIdOrderByStartedAtDesc(repositoryId, userId)
                    .orElseThrow(() -> {
                        if (!repositoryRepository.existsByIdAndUserId(repositoryId, userId)) {
                            return new ResourceNotFoundException("Repository was not found");
                        }
                        return new ResourceNotFoundException("No code analysis run found for this repository");
                    });
            return AnalysisRunResponse.from(run);
        });
        repositoryReadCache.putLatestAnalysis(userId, repositoryId, response);
        return response;
    }

    @Transactional(readOnly = true)
    public AnalysisRunResponse getAnalysis(UUID userId, UUID repositoryId, UUID analysisId) {
        AnalysisRun run = findOwnedAnalysisRun(userId, repositoryId, analysisId);
        return AnalysisRunResponse.from(run);
    }

    public PagedResponse<AnalyzedJavaFileResponse> listAnalyzedFiles(
            UUID userId,
            UUID repositoryId,
            UUID analysisId,
            int page,
            int size
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = clampSize(size);
        Optional<PagedResponse<AnalyzedJavaFileResponse>> cached =
                repositoryReadCache.getAnalyzedFiles(userId, repositoryId, analysisId, safePage, safeSize);
        if (cached.isPresent()) {
            return cached.get();
        }

        PagedResponse<AnalyzedJavaFileResponse> response = readOnlyTransactionTemplate.execute(txStatus -> {
            verifyOwnedAnalysisRun(userId, repositoryId, analysisId);
            Pageable pageable = PageRequest.of(safePage, safeSize);
            Page<AnalyzedJavaFileResponse> result = analyzedJavaFileRepository
                    .findByAnalysisRunIdOrderByFilePathAsc(analysisId, pageable)
                    .map(AnalyzedJavaFileResponse::from);
            return PagedResponse.from(result);
        });
        repositoryReadCache.putAnalyzedFiles(userId, repositoryId, analysisId, safePage, safeSize, response);
        return response;
    }

    public PagedResponse<CodeSymbolResponse> listSymbols(
            UUID userId,
            UUID repositoryId,
            UUID analysisId,
            String symbolTypeParam,
            String query,
            int page,
            int size
    ) {
        SymbolType symbolType = parseSymbolType(symbolTypeParam);
        String normalizedQuery = (query == null || query.isBlank()) ? null : query.trim();
        int safePage = Math.max(page, 0);
        int safeSize = clampSize(size);
        String typeName = symbolType != null ? symbolType.name() : null;

        Optional<PagedResponse<CodeSymbolResponse>> cached = repositoryReadCache.getSymbols(
                userId, repositoryId, analysisId, typeName, normalizedQuery, safePage, safeSize);
        if (cached.isPresent()) {
            return cached.get();
        }

        PagedResponse<CodeSymbolResponse> response = readOnlyTransactionTemplate.execute(txStatus -> {
            verifyOwnedAnalysisRun(userId, repositoryId, analysisId);
            Pageable pageable = PageRequest.of(safePage, safeSize);
            Page<CodeSymbolResponse> result = codeSymbolRepository
                    .searchSymbols(analysisId, symbolType, normalizedQuery, pageable);
            return PagedResponse.from(result);
        });
        repositoryReadCache.putSymbols(
                userId, repositoryId, analysisId, typeName, normalizedQuery, safePage, safeSize, response);
        return response;
    }

    public PagedResponse<CodeRelationshipResponse> listRelationships(
            UUID userId,
            UUID repositoryId,
            UUID analysisId,
            int page,
            int size
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = clampSize(size);
        Optional<PagedResponse<CodeRelationshipResponse>> cached =
                repositoryReadCache.getRelationships(userId, repositoryId, analysisId, safePage, safeSize);
        if (cached.isPresent()) {
            return cached.get();
        }

        PagedResponse<CodeRelationshipResponse> response = readOnlyTransactionTemplate.execute(txStatus -> {
            verifyOwnedAnalysisRun(userId, repositoryId, analysisId);
            Pageable pageable = PageRequest.of(safePage, safeSize);
            Page<CodeRelationshipResponse> result = codeRelationshipRepository
                    .findByAnalysisRunIdOrderBySourceSymbolAscRelationshipTypeAscTargetNameAsc(analysisId, pageable)
                    .map(CodeRelationshipResponse::from);
            return PagedResponse.from(result);
        });
        repositoryReadCache.putRelationships(userId, repositoryId, analysisId, safePage, safeSize, response);
        return response;
    }

    private AnalysisRun findOwnedAnalysisRun(UUID userId, UUID repositoryId, UUID analysisId) {
        return analysisRunRepository
                .findByIdAndRepositoryIdAndRepositoryUserId(analysisId, repositoryId, userId)
                .orElseThrow(() -> {
                    if (!repositoryRepository.existsByIdAndUserId(repositoryId, userId)) {
                        return new ResourceNotFoundException("Repository was not found");
                    }
                    return new ResourceNotFoundException("Analysis run was not found");
                });
    }

    private void verifyOwnedAnalysisRun(UUID userId, UUID repositoryId, UUID analysisId) {
        if (!analysisRunRepository.existsByIdAndRepositoryIdAndRepositoryUserId(analysisId, repositoryId, userId)) {
            if (!repositoryRepository.existsByIdAndUserId(repositoryId, userId)) {
                throw new ResourceNotFoundException("Repository was not found");
            }
            throw new ResourceNotFoundException("Analysis run was not found");
        }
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
