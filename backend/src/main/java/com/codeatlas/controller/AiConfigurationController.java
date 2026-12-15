package com.codeatlas.controller;

import com.codeatlas.dto.*;
import com.codeatlas.exception.UnauthorizedException;
import com.codeatlas.service.AiConfigurationService;
import com.codeatlas.service.AiConnectionTestService;
import com.codeatlas.service.AiConversationService;
import com.codeatlas.service.AiProviderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Authenticated BYOK endpoints for listing supported AI providers, managing
 * encrypted/session-only configurations, and testing provider connectivity.
 */
@RestController
@RequestMapping("/api/v1/ai")
public class AiConfigurationController {

    private final AiProviderService providerService;
    private final AiConfigurationService configurationService;
    private final AiConnectionTestService connectionTestService;
    private final AiConversationService conversationService;

    public AiConfigurationController(
            AiProviderService providerService,
            AiConfigurationService configurationService,
            AiConnectionTestService connectionTestService,
            AiConversationService conversationService
    ) {
        this.providerService = providerService;
        this.configurationService = configurationService;
        this.connectionTestService = connectionTestService;
        this.conversationService = conversationService;
    }

    @GetMapping("/repositories")
    public ResponseEntity<List<AiRepositorySummaryResponse>> listAiRepositories(Authentication authentication) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(conversationService.listUserRepositories(userId));
    }

    @GetMapping("/providers")
    public ResponseEntity<List<AiProviderInfoResponse>> listProviders() {
        return ResponseEntity.ok(providerService.listSupportedProviders());
    }

    @GetMapping("/configurations")
    public ResponseEntity<List<AiConfigurationResponse>> listConfigurations(Authentication authentication) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(configurationService.listUserConfigurations(userId));
    }

    @PostMapping("/configurations")
    public ResponseEntity<AiConfigurationResponse> createConfiguration(
            Authentication authentication,
            @Valid @RequestBody AiConfigurationRequest request
    ) {
        UUID userId = extractUserId(authentication);
        AiConfigurationResponse created = configurationService.createConfiguration(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/configurations/{id}")
    public ResponseEntity<AiConfigurationResponse> updateConfiguration(
            Authentication authentication,
            @PathVariable UUID id,
            @Valid @RequestBody AiConfigurationRequest request
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(configurationService.updateConfiguration(userId, id, request));
    }

    @DeleteMapping("/configurations/{id}")
    public ResponseEntity<MessageResponse> deleteConfiguration(
            Authentication authentication,
            @PathVariable UUID id
    ) {
        UUID userId = extractUserId(authentication);
        configurationService.deleteConfiguration(userId, id);
        return ResponseEntity.ok(new MessageResponse("AI provider configuration deleted successfully"));
    }

    @PostMapping("/providers/test")
    public ResponseEntity<TestAiProviderResponse> testProviderConnection(
            Authentication authentication,
            @Valid @RequestBody TestAiProviderRequest request
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(connectionTestService.testConnection(userId, request));
    }

    private UUID extractUserId(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof UUID userId)) {
            throw new UnauthorizedException("Authentication is required");
        }
        return userId;
    }
}
