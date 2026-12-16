package com.codeatlas.controller;

import com.codeatlas.dto.AiConversationResponse;
import com.codeatlas.dto.UpdateRepositoryContextRequest;
import com.codeatlas.entity.AiProviderId;
import com.codeatlas.service.AiConversationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.Collections;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AiConversationValidationTest {

    private MockMvc mockMvc;
    private AiConversationService conversationService;
    private ObjectMapper objectMapper = new ObjectMapper();

    private Authentication auth;

    @BeforeEach
    void setUp() {
        conversationService = Mockito.mock(AiConversationService.class);
        AiConversationController controller = new AiConversationController(conversationService);
        this.mockMvc = MockMvcBuilders.standaloneSetup(controller).build();

        UUID userId = UUID.randomUUID();
        // Mimic the security context authentication used by JwtAuthenticationFilter
        auth = new UsernamePasswordAuthenticationToken(
                userId, 
                null,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"))
        );
    }

    private AiConversationResponse createMockResponse(UUID id) {
        return new AiConversationResponse(
                id,
                UUID.randomUUID(),
                UUID.randomUUID(),
                "owner/repo",
                AiProviderId.OPENAI,
                "gpt-4o",
                "Test Title",
                0,
                Instant.now(),
                Instant.now(),
                Instant.now()
        );
    }

    @Test
    @DisplayName("Should accept valid UUID in repository context update")
    void shouldAcceptValidUuid() throws Exception {
        UUID conversationId = UUID.randomUUID();
        UUID repoId = UUID.randomUUID();
        UpdateRepositoryContextRequest request = new UpdateRepositoryContextRequest(repoId);

        Mockito.when(conversationService.updateConversationRepositoryContext(any(), eq(conversationId), any()))
                .thenReturn(createMockResponse(conversationId));

        mockMvc.perform(post("/api/v1/ai/conversations/{id}/repository-context", conversationId)
                        .principal(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Should accept null repositoryId (detach)")
    void shouldAcceptNullRepoId() throws Exception {
        UUID conversationId = UUID.randomUUID();
        UpdateRepositoryContextRequest request = new UpdateRepositoryContextRequest(null);

        Mockito.when(conversationService.updateConversationRepositoryContext(any(), eq(conversationId), any()))
                .thenReturn(createMockResponse(conversationId));

        mockMvc.perform(post("/api/v1/ai/conversations/{id}/repository-context", conversationId)
                        .principal(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Should reject invalid UUID string")
    void shouldRejectInvalidUuid() throws Exception {
        UUID conversationId = UUID.randomUUID();
        String json = "{\"repositoryId\": \"not-a-uuid\"}";

        mockMvc.perform(post("/api/v1/ai/conversations/{id}/repository-context", conversationId)
                        .principal(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest());
    }
}
