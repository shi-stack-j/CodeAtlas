package com.codeatlas.controller;

import com.codeatlas.dto.*;
import com.codeatlas.exception.UnauthorizedException;
import com.codeatlas.service.RepositoryAnalysisService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * Authenticated REST endpoints for triggering and inspecting JavaParser repository analysis.
 */
@RestController
@RequestMapping("/api/v1/repositories/{repositoryId}")
public class AnalysisController {

    private final RepositoryAnalysisService analysisService;

    public AnalysisController(RepositoryAnalysisService analysisService) {
        this.analysisService = analysisService;
    }

    @PostMapping("/analyze")
    public ResponseEntity<AnalysisRunResponse> startAnalysis(
            Authentication authentication,
            @PathVariable UUID repositoryId
    ) {
        UUID userId = extractUserId(authentication);
        AnalysisRunResponse response = analysisService.startAnalysis(userId, repositoryId);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    @GetMapping("/analysis")
    public ResponseEntity<AnalysisRunResponse> getLatestAnalysis(
            Authentication authentication,
            @PathVariable UUID repositoryId
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(analysisService.getLatestAnalysis(userId, repositoryId));
    }

    @GetMapping("/analysis/{analysisId}")
    public ResponseEntity<AnalysisRunResponse> getAnalysisById(
            Authentication authentication,
            @PathVariable UUID repositoryId,
            @PathVariable UUID analysisId
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(analysisService.getAnalysis(userId, repositoryId, analysisId));
    }

    @GetMapping("/analysis/{analysisId}/files")
    public ResponseEntity<PagedResponse<AnalyzedJavaFileResponse>> listAnalyzedFiles(
            Authentication authentication,
            @PathVariable UUID repositoryId,
            @PathVariable UUID analysisId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(analysisService.listAnalyzedFiles(userId, repositoryId, analysisId, page, size));
    }

    @GetMapping("/analysis/{analysisId}/symbols")
    public ResponseEntity<PagedResponse<CodeSymbolResponse>> listSymbols(
            Authentication authentication,
            @PathVariable UUID repositoryId,
            @PathVariable UUID analysisId,
            @RequestParam(required = false) String symbolType,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(
                analysisService.listSymbols(userId, repositoryId, analysisId, symbolType, query, page, size)
        );
    }

    @GetMapping("/analysis/{analysisId}/relationships")
    public ResponseEntity<PagedResponse<CodeRelationshipResponse>> listRelationships(
            Authentication authentication,
            @PathVariable UUID repositoryId,
            @PathVariable UUID analysisId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(
                analysisService.listRelationships(userId, repositoryId, analysisId, page, size)
        );
    }

    private UUID extractUserId(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof UUID userId)) {
            throw new UnauthorizedException("Authentication is required");
        }
        return userId;
    }
}

