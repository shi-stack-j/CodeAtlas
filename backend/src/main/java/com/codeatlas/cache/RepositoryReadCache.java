package com.codeatlas.cache;

import com.codeatlas.dto.AnalysisRunResponse;
import com.codeatlas.dto.AnalyzedJavaFileResponse;
import com.codeatlas.dto.CodeRelationshipResponse;
import com.codeatlas.dto.CodeSymbolResponse;
import com.codeatlas.dto.PagedRepositoryFilesResponse;
import com.codeatlas.dto.PagedResponse;
import com.codeatlas.dto.RepositoryFileSummaryResponse;
import com.codeatlas.dto.RepositoryResponse;
import com.codeatlas.entity.CodeRelationship;
import com.codeatlas.entity.CodeSymbol;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Bounded, user-and-repository-isolated read-through cache for immutable/rarely changing
 * repository file listings, repository metadata, and completed JavaParser analysis pages.
 * Every key embeds {@code userId} and {@code repositoryId} to guarantee strict tenant isolation.
 */
@Component
public class RepositoryReadCache {

    public record RagMetadataIndex(
            List<RepositoryFileSummaryResponse> fileSummaries,
            List<CodeSymbol> symbols,
            List<CodeRelationship> relationships
    ) {
    }

    private final ShortTtlCache<String, RepositoryResponse> repositoryCache =
            new ShortTtlCache<>(64, Duration.ofSeconds(60));
    private final ShortTtlCache<String, PagedRepositoryFilesResponse> filesPageCache =
            new ShortTtlCache<>(64, Duration.ofSeconds(120));
    private final ShortTtlCache<String, AnalysisRunResponse> latestAnalysisCache =
            new ShortTtlCache<>(64, Duration.ofSeconds(60));
    private final ShortTtlCache<String, PagedResponse<AnalyzedJavaFileResponse>> analyzedFilesCache =
            new ShortTtlCache<>(64, Duration.ofSeconds(180));
    private final ShortTtlCache<String, PagedResponse<CodeSymbolResponse>> symbolsCache =
            new ShortTtlCache<>(128, Duration.ofSeconds(180));
    private final ShortTtlCache<String, PagedResponse<CodeRelationshipResponse>> relationshipsCache =
            new ShortTtlCache<>(64, Duration.ofSeconds(180));
    private final ShortTtlCache<String, RagMetadataIndex> ragIndexCache =
            new ShortTtlCache<>(12, Duration.ofMinutes(2));

    public Optional<RepositoryResponse> getRepository(UUID userId, UUID repositoryId) {
        return repositoryCache.get(repoKey(userId, repositoryId));
    }

    public void putRepository(UUID userId, UUID repositoryId, RepositoryResponse value) {
        if (value != null && "CONNECTED".equals(value.status())) {
            repositoryCache.put(repoKey(userId, repositoryId), value);
        }
    }

    public Optional<PagedRepositoryFilesResponse> getFilesPage(UUID userId, UUID repositoryId, int page, int size) {
        return filesPageCache.get(repoKey(userId, repositoryId) + ":" + page + ":" + size);
    }

    public void putFilesPage(UUID userId, UUID repositoryId, int page, int size, PagedRepositoryFilesResponse value) {
        if (value != null) {
            filesPageCache.put(repoKey(userId, repositoryId) + ":" + page + ":" + size, value);
        }
    }

    public Optional<AnalysisRunResponse> getLatestAnalysis(UUID userId, UUID repositoryId) {
        return latestAnalysisCache.get(repoKey(userId, repositoryId));
    }

    public void putLatestAnalysis(UUID userId, UUID repositoryId, AnalysisRunResponse value) {
        if (value != null && isTerminalStatus(value.status())) {
            latestAnalysisCache.put(repoKey(userId, repositoryId), value);
        }
    }

    public Optional<PagedResponse<AnalyzedJavaFileResponse>> getAnalyzedFiles(
            UUID userId, UUID repositoryId, UUID analysisId, int page, int size) {
        return analyzedFilesCache.get(analysisKey(userId, repositoryId, analysisId) + ":" + page + ":" + size);
    }

    public void putAnalyzedFiles(
            UUID userId, UUID repositoryId, UUID analysisId, int page, int size,
            PagedResponse<AnalyzedJavaFileResponse> value) {
        if (value != null) {
            analyzedFilesCache.put(analysisKey(userId, repositoryId, analysisId) + ":" + page + ":" + size, value);
        }
    }

    public Optional<PagedResponse<CodeSymbolResponse>> getSymbols(
            UUID userId, UUID repositoryId, UUID analysisId, String symbolType, String query, int page, int size) {
        return symbolsCache.get(symbolsKey(userId, repositoryId, analysisId, symbolType, query, page, size));
    }

    public void putSymbols(
            UUID userId, UUID repositoryId, UUID analysisId, String symbolType, String query, int page, int size,
            PagedResponse<CodeSymbolResponse> value) {
        if (value != null) {
            symbolsCache.put(symbolsKey(userId, repositoryId, analysisId, symbolType, query, page, size), value);
        }
    }

    public Optional<PagedResponse<CodeRelationshipResponse>> getRelationships(
            UUID userId, UUID repositoryId, UUID analysisId, int page, int size) {
        return relationshipsCache.get(analysisKey(userId, repositoryId, analysisId) + ":" + page + ":" + size);
    }

    public void putRelationships(
            UUID userId, UUID repositoryId, UUID analysisId, int page, int size,
            PagedResponse<CodeRelationshipResponse> value) {
        if (value != null) {
            relationshipsCache.put(analysisKey(userId, repositoryId, analysisId) + ":" + page + ":" + size, value);
        }
    }

    public Optional<RagMetadataIndex> getRagIndex(UUID userId, UUID repositoryId, UUID analysisRunId) {
        return ragIndexCache.get(analysisKey(userId, repositoryId, analysisRunId));
    }

    public void putRagIndex(UUID userId, UUID repositoryId, UUID analysisRunId, RagMetadataIndex index) {
        if (index != null) {
            ragIndexCache.put(analysisKey(userId, repositoryId, analysisRunId), index);
        }
    }

    public void evictRepository(UUID repositoryId) {
        if (repositoryId == null) {
            return;
        }
        String marker = ":" + repositoryId;
        repositoryCache.invalidateIf(k -> k.endsWith(marker));
        filesPageCache.invalidateIf(k -> k.contains(marker + ":"));
        evictRepositoryAnalysis(repositoryId);
    }

    public void evictRepositoryAnalysis(UUID repositoryId) {
        if (repositoryId == null) {
            return;
        }
        String marker = ":" + repositoryId;
        latestAnalysisCache.invalidateIf(k -> k.endsWith(marker));
        analyzedFilesCache.invalidateIf(k -> k.contains(marker + ":"));
        symbolsCache.invalidateIf(k -> k.contains(marker + ":"));
        relationshipsCache.invalidateIf(k -> k.contains(marker + ":"));
        ragIndexCache.invalidateIf(k -> k.contains(marker + ":"));
    }

    private static boolean isTerminalStatus(String status) {
        return "COMPLETED".equals(status)
                || "COMPLETED_WITH_ERRORS".equals(status)
                || "FAILED".equals(status);
    }

    private static String repoKey(UUID userId, UUID repositoryId) {
        return userId + ":" + repositoryId;
    }

    private static String analysisKey(UUID userId, UUID repositoryId, UUID analysisId) {
        return userId + ":" + repositoryId + ":" + analysisId;
    }

    private static String symbolsKey(
            UUID userId, UUID repositoryId, UUID analysisId,
            String symbolType, String query, int page, int size) {
        return userId + ":" + repositoryId + ":" + analysisId
                + ":" + (symbolType != null ? symbolType : "")
                + ":" + (query != null ? query : "")
                + ":" + page + ":" + size;
    }
}
