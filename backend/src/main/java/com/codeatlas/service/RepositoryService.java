package com.codeatlas.service;

import com.codeatlas.dto.ConnectRepositoryRequest;
import com.codeatlas.dto.PagedRepositoryFilesResponse;
import com.codeatlas.dto.RepositoryFileDetailResponse;
import com.codeatlas.dto.RepositoryFileSummaryResponse;
import com.codeatlas.dto.RepositoryResponse;
import com.codeatlas.entity.CodeRepository;
import com.codeatlas.entity.RepositoryFile;
import com.codeatlas.entity.RepositoryStatus;
import com.codeatlas.entity.User;
import com.codeatlas.exception.BadRequestException;
import com.codeatlas.exception.ConflictException;
import com.codeatlas.exception.ResourceNotFoundException;
import com.codeatlas.repository.CodeRepositoryRepository;
import com.codeatlas.repository.RepositoryFileRepository;
import com.codeatlas.repository.UserRepository;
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
 * Coordinates public GitHub repository validation, asynchronous ingestion dispatch,
 * ownership checks, file pagination, and cleanup.
 */
@Service
public class RepositoryService {

    private static final int MAX_PAGE_SIZE = 100;

    private final CodeRepositoryRepository repositoryRepository;
    private final RepositoryFileRepository fileRepository;
    private final UserRepository userRepository;
    private final GitHubClient gitHubClient;
    private final RepositoryIngestionWorker ingestionWorker;
    private final TransactionTemplate transactionTemplate;

    public RepositoryService(
            CodeRepositoryRepository repositoryRepository,
            RepositoryFileRepository fileRepository,
            UserRepository userRepository,
            GitHubClient gitHubClient,
            RepositoryIngestionWorker ingestionWorker,
            TransactionTemplate transactionTemplate
    ) {
        this.repositoryRepository = repositoryRepository;
        this.fileRepository = fileRepository;
        this.userRepository = userRepository;
        this.gitHubClient = gitHubClient;
        this.ingestionWorker = ingestionWorker;
        this.transactionTemplate = transactionTemplate;
    }

    public RepositoryResponse connectRepository(UUID userId, ConnectRepositoryRequest request) {
        GitHubUrlParser.GitHubRepoCoordinates coords = GitHubUrlParser.parse(request.url());

        if (repositoryRepository.existsByUserIdAndFullNameIgnoreCase(userId, coords.fullName())) {
            throw new ConflictException("This repository is already connected to your account");
        }

        GitHubClient.GitHubRepositoryMetadata metadata =
                gitHubClient.fetchRepositoryMetadata(coords.owner(), coords.repository());

        if (metadata.isPrivate() || !"public".equalsIgnoreCase(metadata.visibility())) {
            throw new BadRequestException("Only public GitHub repositories are supported");
        }

        String canonicalFullName = metadata.fullName() != null ? metadata.fullName() : coords.fullName();
        String defaultBranch = metadata.defaultBranch() != null && !metadata.defaultBranch().isBlank()
                ? metadata.defaultBranch()
                : "main";

        // Persist the PROCESSING repository in its own committed transaction before launching async work
        CodeRepository savedRepo = transactionTemplate.execute(status -> {
            User ownerUser = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Authenticated user account not found"));

            if (repositoryRepository.existsByUserIdAndFullNameIgnoreCase(userId, canonicalFullName)) {
                throw new ConflictException("This repository is already connected to your account");
            }

            CodeRepository entity = new CodeRepository();
            entity.setUser(ownerUser);
            entity.setGithubRepoId(metadata.id());
            entity.setName(metadata.name());
            entity.setFullName(canonicalFullName);
            entity.setOwnerUsername(metadata.ownerUsername());
            entity.setDescription(metadata.description());
            entity.setHtmlUrl(metadata.htmlUrl());
            entity.setDefaultBranch(defaultBranch);
            entity.setPrimaryLanguage(metadata.primaryLanguage());
            entity.setStarsCount(metadata.starsCount());
            entity.setForksCount(metadata.forksCount());
            entity.setVisibility(metadata.visibility());
            entity.setLastPushedAt(metadata.pushedAt());
            entity.setStatus(RepositoryStatus.PROCESSING);
            entity.setFileCount(0);
            entity.setSyncError(null);
            entity.setLastSynchronizedAt(Instant.now());

            return repositoryRepository.save(entity);
        });

        ingestionWorker.ingestAsync(
                savedRepo.getId(),
                savedRepo.getOwnerUsername(),
                savedRepo.getName(),
                savedRepo.getDefaultBranch()
        );

        return RepositoryResponse.from(savedRepo);
    }

    @Transactional(readOnly = true)
    public List<RepositoryResponse> listUserRepositories(UUID userId) {
        return repositoryRepository.findAllByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(RepositoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public RepositoryResponse getUserRepository(UUID userId, UUID repositoryId) {
        CodeRepository repo = findOwnedRepository(userId, repositoryId);
        return RepositoryResponse.from(repo);
    }

    @Transactional(readOnly = true)
    public PagedRepositoryFilesResponse listRepositoryFiles(
            UUID userId,
            UUID repositoryId,
            int page,
            int size
    ) {
        findOwnedRepository(userId, repositoryId);

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize);

        Page<RepositoryFileSummaryResponse> filesPage =
                fileRepository.findFileSummariesByRepositoryId(repositoryId, pageable);

        return PagedRepositoryFilesResponse.from(filesPage);
    }

    @Transactional(readOnly = true)
    public RepositoryFileDetailResponse getRepositoryFile(
            UUID userId,
            UUID repositoryId,
            UUID fileId
    ) {
        findOwnedRepository(userId, repositoryId);

        RepositoryFile file = fileRepository.findByIdAndRepositoryId(fileId, repositoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Repository file was not found"));

        return RepositoryFileDetailResponse.from(file);
    }

    @Transactional
    public void deleteRepository(UUID userId, UUID repositoryId) {
        CodeRepository repo = findOwnedRepository(userId, repositoryId);
        repositoryRepository.delete(repo);
    }

    private CodeRepository findOwnedRepository(UUID userId, UUID repositoryId) {
        return repositoryRepository.findByIdAndUserId(repositoryId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Repository was not found"));
    }
}
