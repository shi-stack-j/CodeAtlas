package com.codeatlas.controller;

import com.codeatlas.dto.GenerateDocumentRequest;
import com.codeatlas.dto.MessageResponse;
import com.codeatlas.dto.RepositoryDocumentResponse;
import com.codeatlas.exception.UnauthorizedException;
import com.codeatlas.service.DocumentationGenerationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Authenticated endpoints for generating, listing, and managing AI-powered
 * repository documentation persisted per user and repository.
 */
@RestController
@RequestMapping("/api/v1/repositories/{repositoryId}/documents")
public class DocumentationController {

    private final DocumentationGenerationService documentationService;

    public DocumentationController(DocumentationGenerationService documentationService) {
        this.documentationService = documentationService;
    }

    @GetMapping
    public ResponseEntity<List<RepositoryDocumentResponse>> listDocuments(
            Authentication authentication,
            @PathVariable UUID repositoryId
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(documentationService.listDocuments(userId, repositoryId));
    }

    @PostMapping("/generate")
    public ResponseEntity<RepositoryDocumentResponse> generateDocument(
            Authentication authentication,
            @PathVariable UUID repositoryId,
            @Valid @RequestBody GenerateDocumentRequest request
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(documentationService.generateDocument(userId, repositoryId, request));
    }

    @DeleteMapping("/{documentId}")
    public ResponseEntity<MessageResponse> deleteDocument(
            Authentication authentication,
            @PathVariable UUID repositoryId,
            @PathVariable UUID documentId
    ) {
        UUID userId = extractUserId(authentication);
        documentationService.deleteDocument(userId, repositoryId, documentId);
        return ResponseEntity.ok(new MessageResponse("Generated document deleted successfully"));
    }

    private UUID extractUserId(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            throw new UnauthorizedException("Authentication is required");
        }
        try {
            return UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException ex) {
            throw new UnauthorizedException("Invalid authentication principal");
        }
    }
}
