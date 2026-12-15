package com.codeatlas.controller;

import com.codeatlas.dto.ConnectRepositoryRequest;
import com.codeatlas.dto.MessageResponse;
import com.codeatlas.dto.PagedRepositoryFilesResponse;
import com.codeatlas.dto.RepositoryFileDetailResponse;
import com.codeatlas.dto.RepositoryResponse;
import com.codeatlas.exception.UnauthorizedException;
import com.codeatlas.service.RepositoryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Authenticated REST endpoints for connecting, inspecting, and deleting public GitHub repositories.
 */
@RestController
@RequestMapping("/api/v1/repositories")
public class RepositoryController {

    private final RepositoryService repositoryService;

    public RepositoryController(RepositoryService repositoryService) {
        this.repositoryService = repositoryService;
    }

    @PostMapping
    public ResponseEntity<RepositoryResponse> connectRepository(
            Authentication authentication,
            @Valid @RequestBody ConnectRepositoryRequest request
    ) {
        UUID userId = extractUserId(authentication);
        RepositoryResponse queued = repositoryService.connectRepository(userId, request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(queued);
    }

    @GetMapping
    public ResponseEntity<List<RepositoryResponse>> listRepositories(Authentication authentication) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(repositoryService.listUserRepositories(userId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<RepositoryResponse> getRepository(
            Authentication authentication,
            @PathVariable UUID id
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(repositoryService.getUserRepository(userId, id));
    }

    @GetMapping("/{id}/files")
    public ResponseEntity<PagedRepositoryFilesResponse> listRepositoryFiles(
            Authentication authentication,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(repositoryService.listRepositoryFiles(userId, id, page, size));
    }

    @GetMapping("/{id}/files/{fileId}")
    public ResponseEntity<RepositoryFileDetailResponse> getRepositoryFile(
            Authentication authentication,
            @PathVariable UUID id,
            @PathVariable UUID fileId
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(repositoryService.getRepositoryFile(userId, id, fileId));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<MessageResponse> deleteRepository(
            Authentication authentication,
            @PathVariable UUID id
    ) {
        UUID userId = extractUserId(authentication);
        repositoryService.deleteRepository(userId, id);
        return ResponseEntity.ok(new MessageResponse("Repository deleted successfully"));
    }

    private UUID extractUserId(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof UUID userId)) {
            throw new UnauthorizedException("Authentication is required");
        }
        return userId;
    }
}
