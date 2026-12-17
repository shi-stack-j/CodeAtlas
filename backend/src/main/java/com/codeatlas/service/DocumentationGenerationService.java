package com.codeatlas.service;

import com.codeatlas.ai.AiProvider;
import com.codeatlas.ai.AiProviderRegistry;
import com.codeatlas.ai.CustomEndpointValidator;
import com.codeatlas.ai.doc.DocumentationContextBuilder;
import com.codeatlas.dto.AiSourceCitation;
import com.codeatlas.dto.GenerateDocumentRequest;
import com.codeatlas.dto.RepositoryDocumentResponse;
import com.codeatlas.entity.*;
import com.codeatlas.exception.BadRequestException;
import com.codeatlas.exception.ResourceNotFoundException;
import com.codeatlas.repository.AiProviderConfigurationRepository;
import com.codeatlas.repository.CodeRepositoryRepository;
import com.codeatlas.repository.RepositoryDocumentRepository;
import com.codeatlas.repository.UserRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/**
 * Generates and persists structured developer documentation per repository and category
 * using BYOK AI provider configurations and repository analysis intelligence.
 */
@Service
public class DocumentationGenerationService {

    private static final Logger log = LoggerFactory.getLogger(DocumentationGenerationService.class);
    private static final TypeReference<List<AiSourceCitation>> CITATION_LIST_TYPE = new TypeReference<>() {};

    private final RepositoryDocumentRepository documentRepository;
    private final CodeRepositoryRepository codeRepositoryRepository;
    private final UserRepository userRepository;
    private final AiProviderConfigurationRepository configurationRepository;
    private final AiProviderRegistry providerRegistry;
    private final AiCredentialEncryptionService encryptionService;
    private final CustomEndpointValidator endpointValidator;
    private final DocumentationContextBuilder contextBuilder;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    public DocumentationGenerationService(
            RepositoryDocumentRepository documentRepository,
            CodeRepositoryRepository codeRepositoryRepository,
            UserRepository userRepository,
            AiProviderConfigurationRepository configurationRepository,
            AiProviderRegistry providerRegistry,
            AiCredentialEncryptionService encryptionService,
            CustomEndpointValidator endpointValidator,
            DocumentationContextBuilder contextBuilder,
            ObjectMapper objectMapper,
            TransactionTemplate transactionTemplate
    ) {
        this.documentRepository = documentRepository;
        this.codeRepositoryRepository = codeRepositoryRepository;
        this.userRepository = userRepository;
        this.configurationRepository = configurationRepository;
        this.providerRegistry = providerRegistry;
        this.encryptionService = encryptionService;
        this.endpointValidator = endpointValidator;
        this.contextBuilder = contextBuilder;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
    }

    @Transactional(readOnly = true)
    public List<RepositoryDocumentResponse> listDocuments(UUID userId, UUID repositoryId) {
        requireOwnedRepository(userId, repositoryId);
        return documentRepository.findAllByRepositoryIdAndUserIdOrderByUpdatedAtDesc(repositoryId, userId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public RepositoryDocumentResponse generateDocument(
            UUID userId,
            UUID repositoryId,
            GenerateDocumentRequest request
    ) {
        PreparedGeneration prepared = prepareGeneration(userId, repositoryId, request);

        AiProvider.GenerationResult result = prepared.provider().generateCompletion(
                prepared.apiKey(),
                prepared.modelId(),
                prepared.customBaseUrl(),
                List.of(
                        new AiProvider.ChatMessageInput("system", prepared.context().systemPrompt()),
                        new AiProvider.ChatMessageInput("user", prepared.context().userPrompt())
                )
        );

        String sanitizedMarkdown = sanitizeGeneratedContent(result.content(), prepared.apiKey());
        if (sanitizedMarkdown.isBlank()) {
            throw new BadRequestException(
                    prepared.provider().getDisplayName() + " returned empty documentation output."
            );
        }

        return saveGeneratedDocument(
                userId,
                repositoryId,
                request.category(),
                prepared.repositoryFullName(),
                sanitizedMarkdown,
                prepared.provider().getProviderId(),
                result.modelId(),
                prepared.context().analysisRunId(),
                prepared.context().citations()
        );
    }

    @Transactional
    public void deleteDocument(UUID userId, UUID repositoryId, UUID documentId) {
        requireOwnedRepository(userId, repositoryId);
        RepositoryDocument doc = documentRepository
                .findByIdAndRepositoryIdAndUserId(documentId, repositoryId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Generated document not found"));
        documentRepository.delete(doc);
    }

    private PreparedGeneration prepareGeneration(
            UUID userId,
            UUID repositoryId,
            GenerateDocumentRequest request
    ) {
        CodeRepository repository = requireOwnedRepository(userId, repositoryId);
        if (repository.getStatus() != RepositoryStatus.CONNECTED) {
            throw new BadRequestException(
                    "Repository files must finish synchronizing before generating documentation."
            );
        }

        AiProviderConfiguration config = resolveConfiguration(
                userId,
                request.configurationId(),
                request.providerId()
        );
        AiProvider provider = providerRegistry.getRequired(config.getProviderId());
        String customBaseUrl = provider.requiresCustomBaseUrl()
                ? endpointValidator.validateAndNormalize(config.getCustomBaseUrl())
                : null;
        String apiKey = resolveApiKey(config, provider, request.sessionApiKey());

        DocumentationContextBuilder.BuiltDocumentationContext context =
                contextBuilder.buildContext(repository, request.category());

        return new PreparedGeneration(
                repository.getFullName(),
                provider,
                config.getSelectedModelId(),
                customBaseUrl,
                apiKey,
                context
        );
    }

    private RepositoryDocumentResponse saveGeneratedDocument(
            UUID userId,
            UUID repositoryId,
            DocumentationCategory category,
            String repositoryFullName,
            String content,
            AiProviderId providerId,
            String modelId,
            UUID analysisRunId,
            List<AiSourceCitation> citations
    ) {
        String serializedCitations = serializeCitations(citations);
        RepositoryDocumentResponse saved = transactionTemplate.execute(status -> {
            if (!codeRepositoryRepository.existsByIdAndUserId(repositoryId, userId)) {
                throw new ResourceNotFoundException("Repository not found");
            }
            if (!userRepository.existsById(userId)) {
                throw new ResourceNotFoundException("Authenticated user not found");
            }
            CodeRepository repository = codeRepositoryRepository.getReferenceById(repositoryId);
            User user = userRepository.getReferenceById(userId);

            RepositoryDocument doc = documentRepository
                    .findByRepositoryIdAndUserIdAndCategory(repositoryId, userId, category)
                    .orElseGet(() -> {
                        RepositoryDocument created = new RepositoryDocument();
                        created.setRepository(repository);
                        created.setUser(user);
                        created.setCategory(category);
                        created.setVersion(0);
                        return created;
                    });

            doc.setTitle(category.getDisplayName() + " — " + repositoryFullName);
            doc.setContent(content);
            doc.setProviderId(providerId);
            doc.setModelId(modelId);
            doc.setAnalysisRunId(analysisRunId);
            doc.setCitationsJson(serializedCitations);
            doc.setVersion(doc.getVersion() + 1);

            return toResponse(documentRepository.save(doc));
        });

        if (saved == null) {
            throw new IllegalStateException("Failed to persist generated documentation");
        }
        return saved;
    }

    private CodeRepository requireOwnedRepository(UUID userId, UUID repositoryId) {
        return codeRepositoryRepository.findByIdAndUserId(repositoryId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Repository not found"));
    }

    private AiProviderConfiguration resolveConfiguration(
            UUID userId,
            UUID configurationId,
            AiProviderId providerId
    ) {
        if (configurationId != null) {
            return configurationRepository.findByIdAndUserId(configurationId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("AI provider configuration not found"));
        }
        if (providerId != null) {
            return configurationRepository.findByUserIdAndProviderId(userId, providerId)
                    .orElseThrow(() -> new BadRequestException(
                            "No configuration found for " + providerRegistry.getRequired(providerId).getDisplayName()
                                    + ". Configure it in AI Settings first."
                    ));
        }
        return configurationRepository.findAllByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .findFirst()
                .orElseThrow(() -> new BadRequestException(
                        "No AI provider is configured yet. Please configure a provider in AI Settings first."
                ));
    }

    private String resolveApiKey(
            AiProviderConfiguration config,
            AiProvider provider,
            String sessionApiKey
    ) {
        if (config.getCredentialMode() == CredentialMode.SAVED) {
            if (config.getEncryptedApiKey() == null || config.getEncryptionIv() == null) {
                throw new BadRequestException(
                        "Saved credential for " + provider.getDisplayName()
                                + " is missing. Please update your key in AI Settings."
                );
            }
            return encryptionService.decrypt(config.getEncryptedApiKey(), config.getEncryptionIv());
        }

        if (sessionApiKey == null || sessionApiKey.isBlank()) {
            throw new BadRequestException(
                    "Session-only API key is required for " + provider.getDisplayName()
                            + ". Enter your session key in memory to generate documentation."
            );
        }
        return sessionApiKey.trim();
    }

    private String sanitizeGeneratedContent(String content, String apiKey) {
        if (content == null) {
            return "";
        }
        String trimmed = content.trim();
        if (apiKey != null && !apiKey.isBlank()) {
            return trimmed.replace(apiKey, "[REDACTED]");
        }
        return trimmed;
    }

    private String serializeCitations(List<AiSourceCitation> citations) {
        if (citations == null || citations.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(citations);
        } catch (IOException ex) {
            log.warn("Unable to serialize documentation citations: {}", ex.getMessage());
            return null;
        }
    }

    private List<AiSourceCitation> deserializeCitations(String citationsJson) {
        if (citationsJson == null || citationsJson.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(citationsJson, CITATION_LIST_TYPE);
        } catch (IOException ex) {
            return List.of();
        }
    }

    private RepositoryDocumentResponse toResponse(RepositoryDocument doc) {
        return new RepositoryDocumentResponse(
                doc.getId(),
                doc.getRepository().getId(),
                doc.getCategory(),
                doc.getCategory().getDisplayName(),
                doc.getTitle(),
                doc.getContent(),
                doc.getProviderId(),
                doc.getModelId(),
                doc.getAnalysisRunId(),
                deserializeCitations(doc.getCitationsJson()),
                doc.getVersion(),
                doc.getCreatedAt(),
                doc.getUpdatedAt()
        );
    }

    private record PreparedGeneration(
            String repositoryFullName,
            AiProvider provider,
            String modelId,
            String customBaseUrl,
            String apiKey,
            DocumentationContextBuilder.BuiltDocumentationContext context
    ) {
    }
}
