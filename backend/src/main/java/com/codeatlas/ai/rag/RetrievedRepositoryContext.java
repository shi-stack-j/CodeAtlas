package com.codeatlas.ai.rag;

import com.codeatlas.dto.AiSourceCitation;

import java.util.List;
import java.util.UUID;

/**
 * Result of repository context retrieval including prompt-safe formatted context
 * and strictly verified citations pointing to stored files and real line ranges.
 */
public record RetrievedRepositoryContext(
        UUID repositoryId,
        String repositoryFullName,
        String defaultBranch,
        boolean contextFound,
        boolean analysisAvailable,
        String systemPrompt,
        String contextBlock,
        List<AiSourceCitation> citations
) {
}
