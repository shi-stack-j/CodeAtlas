package com.codeatlas.service;

import com.codeatlas.cache.RepositoryReadCache;
import com.codeatlas.dto.ConnectRepositoryRequest;
import com.codeatlas.dto.PagedRepositoryFilesResponse;
import com.codeatlas.dto.RepositoryFileDetailResponse;
import com.codeatlas.dto.RepositoryFileSummaryResponse;
import com.codeatlas.dto.RepositoryResponse;
import com.codeatlas.entity.CodeRepository;
import com.codeatlas.entity.RepositoryStatus;
import com.codeatlas.entity.User;
import com.codeatlas.exception.BadRequestException;
import com.codeatlas.exception.ConflictException;
import com.codeatlas.exception.ExternalServiceException;
import com.codeatlas.exception.ResourceNotFoundException;
import com.codeatlas.repository.CodeRepositoryRepository;
import com.codeatlas.repository.RepositoryFileRepository;
import com.codeatlas.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Coordinates public GitHub repository validation, asynchronous ingestion dispatch,
 * ownership checks, file pagination, and cleanup.
 */
@Service
public class RepositoryService {

    private static final Logger log = LoggerFactory.getLogger(RepositoryService.class);
    private static final int MAX_PAGE_SIZE = 100;
    private static final Duration STALE_PROCESSING_THRESHOLD = Duration.ofMinutes(3);

    private final CodeRepositoryRepository repositoryRepository;
    private final RepositoryFileRepository fileRepository;
    private final UserRepository userRepository;
    private final GitHubClient gitHubClient;
    private final RepositoryIngestionWorker ingestionWorker;
    private final TransactionTemplate transactionTemplate;
    private final TransactionTemplate readOnlyTransactionTemplate;
    private final RepositoryReadCache repositoryReadCache;

    public RepositoryService(
            CodeRepositoryRepository repositoryRepository,
            RepositoryFileRepository fileRepository,
            UserRepository userRepository,
            GitHubClient gitHubClient,
            RepositoryIngestionWorker ingestionWorker,
            TransactionTemplate transactionTemplate,
            RepositoryReadCache repositoryReadCache
    ) {
        this.repositoryRepository = repositoryRepository;
        this.fileRepository = fileRepository;
        this.userRepository = userRepository;
        this.gitHubClient = gitHubClient;
        this.ingestionWorker = ingestionWorker;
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

    public RepositoryResponse connectRepository(UUID userId, ConnectRepositoryRequest request) {
        GitHubUrlParser.GitHubRepoCoordinates coords = GitHubUrlParser.parse(request.url());
        log.info("Connection request received userId={} repo={}", userId, coords.fullName());

        Optional<CodeRepository> existingPreCheck =
                repositoryRepository.findByUserIdAndFullNameIgnoreCase(userId, coords.fullName());
        if (existingPreCheck.isPresent()) {
            CodeRepository existing = existingPreCheck.get();
            log.info("Existing repository found userId={} repositoryId={} fullName={} status={} fileCount={}",
                    userId, existing.getId(), existing.getFullName(), existing.getStatus(), existing.getFileCount());

            if (existing.getStatus() == RepositoryStatus.CONNECTED && existing.getFileCount() > 0) {
                throw new ConflictException("This repository is already connected to your account");
            }
            if (isActivelyProcessing(existing)) {
                log.info("Returning active PROCESSING repository without duplicate job userId={} repositoryId={}",
                        userId, existing.getId());
                return RepositoryResponse.from(existing);
            }
        }

        GitHubClient.GitHubRepositoryMetadata metadata =
                gitHubClient.fetchRepositoryMetadata(coords.owner(), coords.repository());

        if (metadata.isPrivate()) {
            throw new BadRequestException("Private repositories are not supported; only public GitHub repositories can be connected");
        }

        String canonicalFullName = metadata.fullName() != null && !metadata.fullName().isBlank()
                ? metadata.fullName()
                : coords.fullName();
        String canonicalOwner = metadata.ownerUsername() != null && !metadata.ownerUsername().isBlank()
                ? metadata.ownerUsername()
                : coords.owner();
        String canonicalName = metadata.name() != null && !metadata.name().isBlank()
                ? metadata.name()
                : coords.repository();
        String defaultBranch = metadata.defaultBranch() != null && !metadata.defaultBranch().isBlank()
                ? metadata.defaultBranch()
                : "main";

        record ConnectOutcome(CodeRepository repository, boolean dispatchIngestion) {
        }

        // Persist or reset the PROCESSING repository in its own committed transaction before launching async work
        ConnectOutcome outcome = transactionTemplate.execute(status -> {
            if (!userRepository.existsById(userId)) {
                throw new ResourceNotFoundException("Authenticated user account not found");
            }
            User ownerUser = userRepository.getReferenceById(userId);

            Optional<CodeRepository> existingInTx =
                    repositoryRepository.findByUserIdAndFullNameIgnoreCase(userId, canonicalFullName);

            if (existingInTx.isPresent()) {
                CodeRepository existing = existingInTx.get();
                if (existing.getStatus() == RepositoryStatus.CONNECTED && existing.getFileCount() > 0) {
                    throw new ConflictException("This repository is already connected to your account");
                }
                if (isActivelyProcessing(existing)) {
                    return new ConnectOutcome(existing, false);
                }

                // Reset FAILED, stale PROCESSING, or zero-file repository for safe retry
                log.info("Resetting existing repository for retry userId={} repositoryId={} priorStatus={}",
                        userId, existing.getId(), existing.getStatus());
                fileRepository.deleteByRepositoryId(existing.getId());
                fileRepository.flush();
                applyMetadata(existing, metadata, canonicalName, canonicalFullName, canonicalOwner, defaultBranch);
                existing.setStatus(RepositoryStatus.PROCESSING);
                existing.setFileCount(0);
                existing.setSyncError(null);
                existing.setLastSynchronizedAt(Instant.now());
                CodeRepository updated = repositoryRepository.saveAndFlush(existing);
                return new ConnectOutcome(updated, true);
            }

            CodeRepository repo = new CodeRepository();
            repo.setUser(ownerUser);
            applyMetadata(repo, metadata, canonicalName, canonicalFullName, canonicalOwner, defaultBranch);
            repo.setStatus(RepositoryStatus.PROCESSING);
            repo.setFileCount(0);
            repo.setSyncError(null);
            repo.setLastSynchronizedAt(Instant.now());
            CodeRepository created = repositoryRepository.saveAndFlush(repo);
            log.info("Repository record created userId={} repositoryId={} fullName={} branch={}",
                    userId, created.getId(), created.getFullName(), created.getDefaultBranch());
            return new ConnectOutcome(created, true);
        });

        CodeRepository savedRepo = outcome.repository();
        repositoryReadCache.evictRepository(savedRepo.getId());

        if (outcome.dispatchIngestion()) {
            try {
                ingestionWorker.ingestAsync(
                        savedRepo.getId(),
                        savedRepo.getOwnerUsername(),
                        savedRepo.getName(),
                        savedRepo.getDefaultBranch()
                );
                log.info("Ingestion job submitted userId={} repositoryId={} fullName={} branch={}",
                        userId, savedRepo.getId(), savedRepo.getFullName(), savedRepo.getDefaultBranch());
            } catch (TaskRejectedException ex) {
                log.error("Ingestion executor rejected job userId={} repositoryId={}", userId, savedRepo.getId(), ex);
                ingestionWorker.markFailed(
                        savedRepo.getId(),
                        "Ingestion worker queue is temporarily busy. Please try again in a moment."
                );
                throw new ExternalServiceException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Repository ingestion service is temporarily busy. Please retry shortly."
                );
            } catch (RuntimeException ex) {
                log.error("Unexpected failure submitting ingestion job userId={} repositoryId={}",
                        userId, savedRepo.getId(), ex);
                ingestionWorker.markFailed(
                        savedRepo.getId(),
                        "Unable to start background ingestion. Please retry."
                );
                throw new ExternalServiceException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "Unable to dispatch background repository indexing. Please retry."
                );
            }
        }

        return RepositoryResponse.from(savedRepo);
    }

    private boolean isActivelyProcessing(CodeRepository repo) {
        if (repo.getStatus() != RepositoryStatus.PROCESSING) {
            return false;
        }
        if (ingestionWorker.isActivelyIngesting(repo.getId())) {
            return true;
        }
        Instant referenceTime = repo.getLastSynchronizedAt() != null
                ? repo.getLastSynchronizedAt()
                : repo.getUpdatedAt();
        if (referenceTime == null) {
            return false;
        }
        return referenceTime.isAfter(Instant.now().minus(STALE_PROCESSING_THRESHOLD));
    }

    private static void applyMetadata(
            CodeRepository repo,
            GitHubClient.GitHubRepositoryMetadata metadata,
            String canonicalName,
            String canonicalFullName,
            String canonicalOwner,
            String defaultBranch
    ) {
        repo.setGithubRepoId(metadata.id());
        repo.setName(canonicalName);
        repo.setFullName(canonicalFullName);
        repo.setOwnerUsername(canonicalOwner);
        repo.setDescription(metadata.description());
        repo.setHtmlUrl(metadata.htmlUrl());
        repo.setDefaultBranch(defaultBranch);
        repo.setPrimaryLanguage(metadata.primaryLanguage());
        repo.setStarsCount(metadata.starsCount());
        repo.setForksCount(metadata.forksCount());
        repo.setVisibility(metadata.visibility());
        repo.setLastPushedAt(metadata.pushedAt());
    }

    @Transactional(readOnly = true)
    public List<RepositoryResponse> listUserRepositories(UUID userId) {
        return repositoryRepository.findAllByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(RepositoryResponse::from)
                .toList();
    }

    public RepositoryResponse getUserRepository(UUID userId, UUID repositoryId) {
        Optional<RepositoryResponse> cached = repositoryReadCache.getRepository(userId, repositoryId);
        if (cached.isPresent()) {
            return cached.get();
        }
        RepositoryResponse response = readOnlyTransactionTemplate.execute(status ->
                RepositoryResponse.from(findOwnedRepository(userId, repositoryId))
        );
        if (RepositoryStatus.CONNECTED.name().equals(response.status())) {
            repositoryReadCache.putRepository(userId, repositoryId, response);
        }
        return response;
    }

    public PagedRepositoryFilesResponse listRepositoryFiles(
            UUID userId,
            UUID repositoryId,
            int page,
            int size
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        Optional<PagedRepositoryFilesResponse> cached =
                repositoryReadCache.getFilesPage(userId, repositoryId, safePage, safeSize);
        if (cached.isPresent()) {
            return cached.get();
        }

        record LoadedFiles(RepositoryStatus status, PagedRepositoryFilesResponse payload) {
        }
        LoadedFiles loaded = readOnlyTransactionTemplate.execute(txStatus -> {
            CodeRepository repo = findOwnedRepository(userId, repositoryId);
            Pageable pageable = PageRequest.of(safePage, safeSize);
            Page<RepositoryFileSummaryResponse> filesPage =
                    fileRepository.findFileSummariesByRepositoryId(repositoryId, pageable);
            return new LoadedFiles(repo.getStatus(), PagedRepositoryFilesResponse.from(filesPage));
        });

        if (loaded.status() == RepositoryStatus.CONNECTED) {
            repositoryReadCache.putFilesPage(userId, repositoryId, safePage, safeSize, loaded.payload());
        }
        return loaded.payload();
    }

    @Transactional(readOnly = true)
    public RepositoryFileDetailResponse getRepositoryFile(
            UUID userId,
            UUID repositoryId,
            UUID fileId
    ) {
        return fileRepository.findOwnedFileDetail(fileId, repositoryId, userId)
                .orElseThrow(() -> {
                    if (!repositoryRepository.existsByIdAndUserId(repositoryId, userId)) {
                        return new ResourceNotFoundException("Repository was not found");
                    }
                    return new ResourceNotFoundException("Repository file was not found");
                });
    }

    @Transactional
    public void deleteRepository(UUID userId, UUID repositoryId) {
        CodeRepository repo = findOwnedRepository(userId, repositoryId);
        repositoryReadCache.evictRepository(repositoryId);
        repositoryRepository.delete(repo);
    }

    private CodeRepository findOwnedRepository(UUID userId, UUID repositoryId) {
        return repositoryRepository.findByIdAndUserId(repositoryId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Repository was not found"));
    }
}
