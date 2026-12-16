package com.codeatlas.controller;

import com.codeatlas.dto.*;
import com.codeatlas.exception.UnauthorizedException;
import com.codeatlas.service.AiConversationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.UUID;

/**
 * Authenticated AI conversation management and message generation endpoints
 * (synchronous and Server-Sent Events streaming).
 */
@RestController
@RequestMapping("/api/v1/ai/conversations")
public class AiConversationController {

    private final AiConversationService conversationService;

    public AiConversationController(AiConversationService conversationService) {
        this.conversationService = conversationService;
    }

    @GetMapping
    public ResponseEntity<List<AiConversationResponse>> listConversations(Authentication authentication) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(conversationService.listConversations(userId));
    }

    @PostMapping
    public ResponseEntity<AiConversationResponse> createConversation(
            Authentication authentication,
            @Valid @RequestBody(required = false) CreateConversationRequest request
    ) {
        UUID userId = extractUserId(authentication);
        AiConversationResponse created = conversationService.createConversation(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<AiConversationResponse> getConversation(
            Authentication authentication,
            @PathVariable UUID id
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(conversationService.getConversation(userId, id));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<AiConversationResponse> renameConversation(
            Authentication authentication,
            @PathVariable UUID id,
            @Valid @RequestBody RenameConversationRequest request
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(conversationService.renameConversation(userId, id, request));
    }

    @PostMapping("/{id}/repository-context")
    public ResponseEntity<AiConversationResponse> updateRepositoryContext(
            Authentication authentication,
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) UpdateRepositoryContextRequest request
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(conversationService.updateConversationRepositoryContext(userId, id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<MessageResponse> deleteConversation(
            Authentication authentication,
            @PathVariable UUID id
    ) {
        UUID userId = extractUserId(authentication);
        conversationService.deleteConversation(userId, id);
        return ResponseEntity.ok(new MessageResponse("Conversation deleted successfully"));
    }

    @GetMapping("/{id}/messages")
    public ResponseEntity<PagedResponse<AiMessageResponse>> listMessages(
            Authentication authentication,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(conversationService.listMessages(userId, id, page, size));
    }

    @PostMapping("/{id}/messages")
    public ResponseEntity<SendMessageResponse> sendMessage(
            Authentication authentication,
            @PathVariable UUID id,
            @Valid @RequestBody SendChatMessageRequest request
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(conversationService.sendMessage(userId, id, request));
    }

    @PostMapping(value = "/{id}/messages/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamMessage(
            Authentication authentication,
            @PathVariable UUID id,
            @Valid @RequestBody SendChatMessageRequest request
    ) {
        UUID userId = extractUserId(authentication);
        return conversationService.streamMessage(userId, id, request);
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
