package com.codeatlas.service;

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
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Executes GitHub tree discovery and source-file ingestion asynchronously
 * after the initial PROCESSING repository record has committed.
 */
@Component
public class RepositoryIngestionWorker {

    private static final Logger log = LoggerFactory.getLogger(RepositoryIngestionWorker.class);

    private final CodeRepositoryRepository repositoryRepository;
    private final RepositoryFileRepository fileRepository;
    private final GitHubClient gitHubClient;
    private final TransactionTemplate transactionTemplate;

    public RepositoryIngestionWorker(
            CodeRepositoryRepository repositoryRepository,
            RepositoryFileRepository fileRepository,
            GitHubClient gitHubClient,
            TransactionTemplate transactionTemplate
    ) {
        this.repositoryRepository = repositoryRepository;
        this.fileRepository = fileRepository;
        this.gitHubClient = gitHubClient;
        this.transactionTemplate = transactionTemplate;
    }

    @Async("repositoryIngestionExecutor")
    public void ingestAsync(UUID repositoryId, String owner, String repoName, String defaultBranch) {
        try {
            List<GitHubClient.GitHubTreeEntry> treeEntries =
                    gitHubClient.fetchRecursiveTree(owner, repoName, defaultBranch);

            List<StagedFile> stagedFiles = collectEligibleFiles(owner, repoName, defaultBranch, treeEntries);

            transactionTemplate.executeWithoutResult(status -> {
                CodeRepository repo = repositoryRepository.findById(repositoryId).orElse(null);
                if (repo == null) {
                    return;
                }

                List<RepositoryFile> entities = stagedFiles.stream()
                        .map(staged -> toEntity(repo, staged))
                        .toList();

                if (!entities.isEmpty()) {
                    fileRepository.saveAll(entities);
                }

                repo.setFileCount(entities.size());
                repo.setStatus(RepositoryStatus.CONNECTED);
                repo.setSyncError(null);
                repo.setLastSynchronizedAt(Instant.now());
                repositoryRepository.save(repo);
            });
        } catch (Exception ex) {
            log.warn("Repository ingestion failed for repositoryId={} ({}/{}): {}",
                    repositoryId, owner, repoName, ex.getMessage());

            String safeError = toSafeFailureMessage(ex);
            transactionTemplate.executeWithoutResult(status ->
                    repositoryRepository.findById(repositoryId).ifPresent(repo -> {
                        repo.setStatus(RepositoryStatus.FAILED);
                        repo.setSyncError(safeError);
                        repo.setLastSynchronizedAt(Instant.now());
                        repositoryRepository.save(repo);
                    })
            );
        }
    }

    private List<StagedFile> collectEligibleFiles(
            String owner,
            String repoName,
            String defaultBranch,
            List<GitHubClient.GitHubTreeEntry> treeEntries
    ) {
        List<StagedFile> collected = new ArrayList<>();
        Set<String> seenPaths = new HashSet<>();
        long totalBytes = 0L;

        for (GitHubClient.GitHubTreeEntry entry : treeEntries) {
            if (collected.size() >= GitHubIngestionPolicy.MAX_FILES_PER_REPOSITORY) {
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

            String content = gitHubClient.fetchFileContent(owner, repoName, defaultBranch, path);
            if (content == null || content.isEmpty()) {
                continue;
            }

            long actualBytes = content.getBytes(StandardCharsets.UTF_8).length;
            if (actualBytes > GitHubIngestionPolicy.MAX_FILE_SIZE_BYTES) {
                continue;
            }
            if (totalBytes + actualBytes > GitHubIngestionPolicy.MAX_TOTAL_CONTENT_BYTES) {
                break;
            }
            if (GitHubIngestionPolicy.isBinaryContent(content)) {
                continue;
            }

            String fileName = GitHubIngestionPolicy.extractFileName(path);
            String extension = GitHubIngestionPolicy.extractExtension(fileName);
            String language = GitHubIngestionPolicy.detectLanguage(fileName, extension);

            collected.add(new StagedFile(
                    path,
                    fileName,
                    extension,
                    entry.sha() != null ? entry.sha() : "",
                    actualBytes,
                    language,
                    content
            ));
            totalBytes += actualBytes;
        }

        return collected;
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
        return "Repository indexing failed while retrieving files from GitHub. Please remove and try again.";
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
