package com.codeatlas.service;

import com.codeatlas.cache.RepositoryReadCache;
import com.codeatlas.entity.CodeRepository;
import com.codeatlas.entity.RepositoryFile;
import com.codeatlas.entity.RepositoryStatus;
import com.codeatlas.exception.BadRequestException;
import com.codeatlas.exception.ExternalServiceException;
import com.codeatlas.exception.ResourceNotFoundException;
import com.codeatlas.repository.CodeRepositoryRepository;
import com.codeatlas.repository.RepositoryFileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;

/**
 * Executes GitHub tree discovery and source-file ingestion asynchronously
 * after the initial PROCESSING repository record has committed.
 */
@Component
public class RepositoryIngestionWorker {

    private static final Logger log = LoggerFactory.getLogger(RepositoryIngestionWorker.class);
    private static final int CONCURRENT_FETCH_LIMIT = 8;
    private static final int PERSIST_BATCH_SIZE = 30;

    private final CodeRepositoryRepository repositoryRepository;
    private final RepositoryFileRepository fileRepository;
    private final GitHubClient gitHubClient;
    private final TransactionTemplate transactionTemplate;
    private final RepositoryReadCache repositoryReadCache;
    private final Set<UUID> activeIngestions = ConcurrentHashMap.newKeySet();

    public RepositoryIngestionWorker(
            CodeRepositoryRepository repositoryRepository,
            RepositoryFileRepository fileRepository,
            GitHubClient gitHubClient,
            TransactionTemplate transactionTemplate,
            RepositoryReadCache repositoryReadCache
    ) {
        this.repositoryRepository = repositoryRepository;
        this.fileRepository = fileRepository;
        this.gitHubClient = gitHubClient;
        this.transactionTemplate = transactionTemplate;
        this.repositoryReadCache = repositoryReadCache;
    }

    public boolean isActivelyIngesting(UUID repositoryId) {
        return repositoryId != null && activeIngestions.contains(repositoryId);
    }

    @Async("repositoryIngestionExecutor")
    public void ingestAsync(UUID repositoryId, String owner, String repoName, String defaultBranch) {
        activeIngestions.add(repositoryId);
        long startNanos = System.nanoTime();
        log.info("Ingestion worker started repositoryId={} repo={}/{} branch={}",
                repositoryId, owner, repoName, defaultBranch);
        try {
            long treeStartNanos = System.nanoTime();
            List<GitHubClient.GitHubTreeEntry> treeEntries =
                    gitHubClient.fetchRecursiveTree(owner, repoName, defaultBranch);
            long treeMs = (System.nanoTime() - treeStartNanos) / 1_000_000L;
            log.info("GitHub tree fetched repositoryId={} repo={}/{} branch={} totalTreeEntries={} elapsedMs={}",
                    repositoryId, owner, repoName, defaultBranch, treeEntries.size(), treeMs);

            long downloadStartNanos = System.nanoTime();
            IngestionDownloadResult downloadResult =
                    collectEligibleFiles(repositoryId, owner, repoName, defaultBranch, treeEntries);
            long downloadMs = (System.nanoTime() - downloadStartNanos) / 1_000_000L;
            List<StagedFile> stagedFiles = downloadResult.stagedFiles();

            log.info("GitHub files downloaded repositoryId={} eligibleCount={} downloadedCount={} failedCount={} skippedCount={} totalBytes={} elapsedMs={}",
                    repositoryId,
                    downloadResult.eligibleCount(),
                    stagedFiles.size(),
                    downloadResult.failedCount(),
                    downloadResult.skippedCount(),
                    downloadResult.totalBytes(),
                    downloadMs);

            if (downloadResult.failedCount() > 0 && !stagedFiles.isEmpty()) {
                log.warn("Partial GitHub download failure repositoryId={} repo={}/{} succeeded={} failed={}",
                        repositoryId, owner, repoName, stagedFiles.size(), downloadResult.failedCount());
            }

            if (downloadResult.eligibleCount() > 0 && stagedFiles.isEmpty() && downloadResult.failedCount() > 0) {
                throw new ExternalServiceException(
                        HttpStatus.BAD_GATEWAY,
                        "Found " + downloadResult.eligibleCount()
                                + " eligible source files on GitHub, but none could be downloaded. Please retry shortly."
                );
            }

            long persistStartNanos = System.nanoTime();
            int persistedCount = persistStagedFiles(repositoryId, stagedFiles);
            long persistMs = (System.nanoTime() - persistStartNanos) / 1_000_000L;
            long totalMs = (System.nanoTime() - startNanos) / 1_000_000L;

            log.info("Ingestion completed repositoryId={} repo={}/{} persistedFiles={} persistMs={} totalMs={}",
                    repositoryId, owner, repoName, persistedCount, persistMs, totalMs);
            repositoryReadCache.evictRepository(repositoryId);
        } catch (Exception ex) {
            long totalMs = (System.nanoTime() - startNanos) / 1_000_000L;
            log.error("Ingestion failed repositoryId={} repo={}/{} elapsedMs={} errorClass={} message={}",
                    repositoryId, owner, repoName, totalMs, ex.getClass().getSimpleName(), ex.getMessage(), ex);

            String safeError = toSafeFailureMessage(ex);
            markFailed(repositoryId, safeError);
        } finally {
            activeIngestions.remove(repositoryId);
        }
    }

    public void markFailed(UUID repositoryId, String safeError) {
        transactionTemplate.executeWithoutResult(status ->
                repositoryRepository.findById(repositoryId).ifPresent(repo -> {
                    repo.setStatus(RepositoryStatus.FAILED);
                    repo.setSyncError(safeError);
                    repo.setLastSynchronizedAt(Instant.now());
                    repositoryRepository.save(repo);
                })
        );
        repositoryReadCache.evictRepository(repositoryId);
    }

    private int persistStagedFiles(UUID repositoryId, List<StagedFile> stagedFiles) {
        Integer persisted = transactionTemplate.execute(status -> {
            CodeRepository repo = repositoryRepository.findById(repositoryId).orElse(null);
            if (repo == null) {
                log.warn("Repository record missing before persisting files repositoryId={}", repositoryId);
                return 0;
            }

            // Ensure idempotent persistence if retrying after partial/failed prior sync
            fileRepository.deleteByRepositoryId(repositoryId);
            fileRepository.flush();

            List<RepositoryFile> entities = stagedFiles.stream()
                    .map(staged -> toEntity(repo, staged))
                    .toList();

            for (int i = 0; i < entities.size(); i += PERSIST_BATCH_SIZE) {
                int end = Math.min(i + PERSIST_BATCH_SIZE, entities.size());
                fileRepository.saveAll(entities.subList(i, end));
                fileRepository.flush();
            }

            repo.setFileCount(entities.size());
            repo.setStatus(RepositoryStatus.CONNECTED);
            repo.setSyncError(null);
            repo.setLastSynchronizedAt(Instant.now());
            repositoryRepository.save(repo);
            return entities.size();
        });
        return persisted != null ? persisted : 0;
    }

    private enum FetchOutcomeType {
        SUCCESS,
        FAILED,
        SKIPPED
    }

    private record FetchAttemptResult(FetchOutcomeType type, StagedFile file) {
        static FetchAttemptResult success(StagedFile file) {
            return new FetchAttemptResult(FetchOutcomeType.SUCCESS, file);
        }

        static FetchAttemptResult failed() {
            return new FetchAttemptResult(FetchOutcomeType.FAILED, null);
        }

        static FetchAttemptResult skipped() {
            return new FetchAttemptResult(FetchOutcomeType.SKIPPED, null);
        }
    }

    private record IngestionDownloadResult(
            int eligibleCount,
            int failedCount,
            int skippedCount,
            long totalBytes,
            List<StagedFile> stagedFiles
    ) {
    }

    private IngestionDownloadResult collectEligibleFiles(
            UUID repositoryId,
            String owner,
            String repoName,
            String defaultBranch,
            List<GitHubClient.GitHubTreeEntry> treeEntries
    ) {
        List<GitHubClient.GitHubTreeEntry> candidates = new ArrayList<>();
        Set<String> seenPaths = new HashSet<>();
        long projectedBytes = 0L;

        for (GitHubClient.GitHubTreeEntry entry : treeEntries) {
            if (candidates.size() >= GitHubIngestionPolicy.MAX_FILES_PER_REPOSITORY) {
                break;
            }
            if (!"blob".equalsIgnoreCase(entry.type())) {
                continue;
            }
            String path = entry.path();
            if (!seenPaths.add(path)) {
                continue;
            }
            if (!GitHubIngestionPolicy.isPathEligible(path, entry.size())) {
                continue;
            }
            if (projectedBytes + entry.size() > GitHubIngestionPolicy.MAX_TOTAL_CONTENT_BYTES) {
                continue;
            }
            candidates.add(entry);
            projectedBytes += entry.size();
        }

        log.info("Eligible GitHub files identified repositoryId={} eligibleCount={} projectedBytes={}",
                repositoryId, candidates.size(), projectedBytes);

        if (candidates.isEmpty()) {
            return new IngestionDownloadResult(0, 0, 0, 0L, List.of());
        }

        Set<String> targetPaths = new LinkedHashSet<>(candidates.size());
        for (GitHubClient.GitHubTreeEntry entry : candidates) {
            targetPaths.add(entry.path());
        }

        // Fast path: download repository archive zipball in a single HTTPS request when supported
        Map<String, String> archiveContents = gitHubClient
                .fetchRepositoryFilesArchive(owner, repoName, defaultBranch, targetPaths)
                .orElse(Map.of());

        List<GitHubClient.GitHubTreeEntry> missingFromArchive = new ArrayList<>();
        for (GitHubClient.GitHubTreeEntry entry : candidates) {
            if (!archiveContents.containsKey(entry.path())) {
                missingFromArchive.add(entry);
            }
        }

        Map<String, FetchAttemptResult> fetchedFallback = Map.of();
        if (!missingFromArchive.isEmpty()) {
            fetchedFallback = fetchIndividuallyConcurrently(owner, repoName, defaultBranch, missingFromArchive);
        }

        List<StagedFile> collected = new ArrayList<>(candidates.size());
        long totalBytes = 0L;
        int failedCount = 0;
        int skippedCount = 0;

        for (GitHubClient.GitHubTreeEntry entry : candidates) {
            FetchAttemptResult attempt;
            String archiveContent = archiveContents.get(entry.path());
            if (archiveContent != null) {
                attempt = validateAndStage(entry, archiveContent);
            } else {
                attempt = fetchedFallback.getOrDefault(entry.path(), FetchAttemptResult.failed());
            }

            if (attempt.type() == FetchOutcomeType.FAILED) {
                failedCount++;
                continue;
            }
            if (attempt.type() == FetchOutcomeType.SKIPPED || attempt.file() == null) {
                skippedCount++;
                continue;
            }

            StagedFile staged = attempt.file();
            if (collected.size() >= GitHubIngestionPolicy.MAX_FILES_PER_REPOSITORY) {
                break;
            }
            if (totalBytes + staged.fileSize() > GitHubIngestionPolicy.MAX_TOTAL_CONTENT_BYTES) {
                break;
            }
            collected.add(staged);
            totalBytes += staged.fileSize();
        }

        return new IngestionDownloadResult(candidates.size(), failedCount, skippedCount, totalBytes, collected);
    }

    private Map<String, FetchAttemptResult> fetchIndividuallyConcurrently(
            String owner,
            String repoName,
            String defaultBranch,
            List<GitHubClient.GitHubTreeEntry> candidates
    ) {
        record IndexedResult(String path, FetchAttemptResult result) {
        }

        List<CompletableFuture<IndexedResult>> futures = new ArrayList<>(candidates.size());
        Semaphore concurrencyLimiter = new Semaphore(CONCURRENT_FETCH_LIMIT);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (GitHubClient.GitHubTreeEntry entry : candidates) {
                futures.add(CompletableFuture.supplyAsync(() -> {
                    boolean acquired = false;
                    try {
                        concurrencyLimiter.acquire();
                        acquired = true;
                        String content = gitHubClient.fetchFileContent(owner, repoName, defaultBranch, entry.path());
                        return new IndexedResult(entry.path(), validateAndStage(entry, content));
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        return new IndexedResult(entry.path(), FetchAttemptResult.failed());
                    } finally {
                        if (acquired) {
                            concurrencyLimiter.release();
                        }
                    }
                }, executor));
            }
        }

        Map<String, FetchAttemptResult> results = new ConcurrentHashMap<>(candidates.size());
        for (CompletableFuture<IndexedResult> future : futures) {
            IndexedResult item;
            try {
                item = future.join();
            } catch (RuntimeException ex) {
                if (ex.getCause() instanceof ExternalServiceException externalEx) {
                    throw externalEx;
                }
                continue;
            }
            results.put(item.path(), item.result());
        }
        return results;
    }

    private FetchAttemptResult validateAndStage(GitHubClient.GitHubTreeEntry entry, String content) {
        if (content == null) {
            return FetchAttemptResult.failed();
        }
        if (content.isEmpty()) {
            return FetchAttemptResult.skipped();
        }
        long actualBytes = content.getBytes(StandardCharsets.UTF_8).length;
        if (actualBytes > GitHubIngestionPolicy.MAX_FILE_SIZE_BYTES
                || GitHubIngestionPolicy.isBinaryContent(content)) {
            return FetchAttemptResult.skipped();
        }
        String path = entry.path();
        String fileName = GitHubIngestionPolicy.extractFileName(path);
        String extension = GitHubIngestionPolicy.extractExtension(fileName);
        String language = GitHubIngestionPolicy.detectLanguage(fileName, extension);
        return FetchAttemptResult.success(new StagedFile(
                path,
                fileName,
                extension,
                entry.sha() != null ? entry.sha() : "",
                actualBytes,
                language,
                content
        ));
    }

    private RepositoryFile toEntity(CodeRepository repo, StagedFile staged) {
        RepositoryFile file = new RepositoryFile();
        file.setRepository(repo);
        file.setFilePath(staged.filePath());
        file.setFileName(staged.fileName());
        file.setFileExtension(staged.fileExtension());
        file.setBlobSha(staged.blobSha());
        file.setFileSize(staged.fileSize());
        file.setDetectedLanguage(staged.detectedLanguage());
        file.setFileContent(staged.fileContent());
        return file;
    }

    private static String toSafeFailureMessage(Exception ex) {
        if (ex instanceof ExternalServiceException
                || ex instanceof BadRequestException
                || ex instanceof ResourceNotFoundException) {
            return ex.getMessage();
        }
        return "Repository indexing failed while retrieving files from GitHub. Please retry or remove the repository.";
    }

    private record StagedFile(
            String filePath,
            String fileName,
            String fileExtension,
            String blobSha,
            long fileSize,
            String detectedLanguage,
            String fileContent
    ) {
    }
}
