package com.codeatlas.dto;

import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Attaches or detaches (null repositoryId) a user-owned repository for AI RAG chat context.
 */
public record UpdateRepositoryContextRequest(UUID repositoryId) {
}
