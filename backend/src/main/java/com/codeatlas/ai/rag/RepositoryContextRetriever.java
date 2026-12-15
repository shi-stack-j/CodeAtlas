package com.codeatlas.ai.rag;

import java.util.UUID;

/**
 * Modular contract for retrieving repository-grounded context and citations for a user query.
 * Designed so semantic/vector retrieval strategies can be composed or swapped later.
 */
public interface RepositoryContextRetriever {

    RetrievedRepositoryContext retrieveContext(UUID userId, UUID repositoryId, String question);
}
