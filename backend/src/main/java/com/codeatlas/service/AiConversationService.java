package com.codeatlas.service;

import com.codeatlas.ai.AiProvider;
import com.codeatlas.ai.AiProviderRegistry;
import com.codeatlas.ai.CustomEndpointValidator;
import com.codeatlas.ai.rag.RepositoryContextRetriever;
import com.codeatlas.ai.rag.RetrievedRepositoryContext;
import com.codeatlas.dto.*;
import com.codeatlas.entity.*;
import com.codeatlas.exception.BadRequestException;
import com.codeatlas.exception.ExternalServiceException;
import com.codeatlas.exception.ResourceNotFoundException;
import com.codeatlas.repository.*;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Manages user-owned AI conversations, repository-grounded RAG context injection,
 * synchronous completions, and Server-Sent Events (SSE) streaming completions.
 */
@Service
public class AiConversationService {

    private static final Logger log = LoggerFactory.getLogger(AiConversationService.class);

    static final String DEFAULT_CONVERSATION_TITLE = "New Chat";
    static final int MAX_CONTEXT_MESSAGES = 20;
    private static final int MAX_HISTORY_CHARS = 16000;
    private static final long SSE_TIMEOUT_MS = 180_000L;
    private static final TypeReference<List<AiSourceCitation>> CITATION_LIST_TYPE = new TypeReference<>() {};

    private final AiConversationRepository conversationRepository;
    private final AiMessageRepository messageRepository;
    private final AiProviderConfigurationRepository configurationRepository;
    private final UserRepository userRepository;
    private final CodeRepositoryRepository codeRepositoryRepository;
    private final AnalysisRunRepository analysisRunRepository;
    private final AiProviderRegistry providerRegistry;
    private final AiCredentialEncryptionService encryptionService;
    private final CustomEndpointValidator endpointValidator;
    private final RepositoryContextRetriever repositoryContextRetriever;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final Executor aiChatExecutor;

    public AiConversationService(
            AiConversationRepository conversationRepository,
            AiMessageRepository messageRepository,
            AiProviderConfigurationRepository configurationRepository,
            UserRepository userRepository,
            CodeRepositoryRepository codeRepositoryRepository,
            AnalysisRunRepository analysisRunRepository,
            AiProviderRegistry providerRegistry,
            AiCredentialEncryptionService encryptionService,
            CustomEndpointValidator endpointValidator,
            RepositoryContextRetriever repositoryContextRetriever,
            ObjectMapper objectMapper,
            TransactionTemplate transactionTemplate,
            @Qualifier("aiChatExecutor") Executor aiChatExecutor
    ) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.configurationRepository = configurationRepository;
        this.userRepository = userRepository;
        this.codeRepositoryRepository = codeRepositoryRepository;
        this.analysisRunRepository = analysisRunRepository;
        this.providerRegistry = providerRegistry;
        this.encryptionService = encryptionService;
        this.endpointValidator = endpointValidator;
        this.repositoryContextRetriever = repositoryContextRetriever;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
        this.aiChatExecutor = aiChatExecutor;
    }

    @Transactional(readOnly = true)
    public List<AiRepositorySummaryResponse> listUserRepositories(UUID userId) {
        List<CodeRepository> repos = codeRepositoryRepository.findAllByUserIdOrderByCreatedAtDesc(userId);
        if (repos.isEmpty()) {
            return List.of();
        }
        List<UUID> repoIds = repos.stream().map(CodeRepository::getId).toList();
        Map<UUID, AnalysisStatus> latestStatuses = new HashMap<>();
        for (AnalysisRunRepository.LatestAnalysisStatusProjection row :
                analysisRunRepository.findLatestStatusesForRepositories(repoIds)) {
            latestStatuses.putIfAbsent(row.repositoryId(), row.status());
        }
        return repos.stream()
                .map(repo -> new AiRepositorySummaryResponse(
                        repo.getId(),
                        repo.getName(),
                        repo.getFullName(),
                        repo.getPrimaryLanguage(),
                        repo.getDefaultBranch(),
                        repo.getStatus(),
                        repo.getFileCount(),
                        latestStatuses.get(repo.getId()),
                        repo.getLastSynchronizedAt()
                ))
                .toList();
    }

    @Transactional
    public AiConversationResponse createConversation(UUID userId, CreateConversationRequest request) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("Authenticated user account was not found");
        }
        User user = userRepository.getReferenceById(userId);

        UUID requestedConfigId = request != null ? request.configurationId() : null;
        AiProviderId requestedProviderId = request != null ? request.providerId() : null;
        AiProviderConfiguration configuration = resolveConfigurationForCreate(userId, requestedConfigId, requestedProviderId);

        CodeRepository attachedRepo = null;
        if (request != null && request.repositoryId() != null) {
            attachedRepo = requireOwnedRepository(userId, request.repositoryId());
        }

        String rawTitle = request != null ? request.title() : null;
        String normalizedTitle = normalizeTitle(rawTitle);

        AiConversation conversation = new AiConversation();
        conversation.setUser(user);
        conversation.setConfigurationId(configuration.getId());
        conversation.setRepositoryId(attachedRepo != null ? attachedRepo.getId() : null);
        conversation.setProviderId(configuration.getProviderId());
        conversation.setModelId(configuration.getSelectedModelId());
        conversation.setTitle(normalizedTitle);
        conversation.setMessageCount(0);

        AiConversation saved = conversationRepository.save(conversation);
        return toConversationResponse(saved, attachedRepo != null ? attachedRepo.getFullName() : null);
    }

    @Transactional(readOnly = true)
    public List<AiConversationResponse> listConversations(UUID userId) {
        Map<UUID, String> repoNames = new HashMap<>();
        for (CodeRepositoryRepository.RepoNameProjection repo : codeRepositoryRepository.findRepoNamesByUserId(userId)) {
            repoNames.put(repo.id(), repo.fullName());
        }
        return conversationRepository.findAllByUserIdOrderByUpdatedAtDesc(userId)
                .stream()
                .map(conv -> toConversationResponse(conv, resolveRepoFullName(conv.getRepositoryId(), repoNames)))
                .toList();
    }

    @Transactional(readOnly = true)
    public AiConversationResponse getConversation(UUID userId, UUID conversationId) {
        AiConversation conversation = requireOwnedConversation(userId, conversationId);
        return toConversationResponse(conversation, lookupRepoFullName(userId, conversation.getRepositoryId()));
    }

    @Transactional
    public AiConversationResponse renameConversation(
            UUID userId,
            UUID conversationId,
            RenameConversationRequest request
    ) {
        AiConversation conversation = requireOwnedConversation(userId, conversationId);
        conversation.setTitle(normalizeTitle(request.title()));
        AiConversation saved = conversationRepository.save(conversation);
        return toConversationResponse(saved, lookupRepoFullName(userId, saved.getRepositoryId()));
    }

    @Transactional
    public AiConversationResponse updateConversationRepositoryContext(
            UUID userId,
            UUID conversationId,
            UpdateRepositoryContextRequest request
    ) {
        AiConversation conversation = requireOwnedConversation(userId, conversationId);
        String repoFullName = null;
        if (request != null && request.repositoryId() != null) {
            CodeRepository repo = requireOwnedRepository(userId, request.repositoryId());
            conversation.setRepositoryId(repo.getId());
            repoFullName = repo.getFullName();
        } else {
            conversation.setRepositoryId(null);
        }
        AiConversation saved = conversationRepository.save(conversation);
        return toConversationResponse(saved, repoFullName);
    }

    @Transactional
    public void deleteConversation(UUID userId, UUID conversationId) {
        AiConversation conversation = requireOwnedConversation(userId, conversationId);
        conversationRepository.delete(conversation);
    }

    @Transactional(readOnly = true)
    public PagedResponse<AiMessageResponse> listMessages(UUID userId, UUID conversationId, int page, int size) {
        requireOwnedConversation(userId, conversationId);
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Page<AiMessageResponse> mapped = messageRepository
                .findByConversationIdOrderByCreatedAtAsc(conversationId, PageRequest.of(safePage, safeSize))
                .map(this::toMessageResponse);
        return PagedResponse.from(mapped);
    }

    public SendMessageResponse sendMessage(UUID userId, UUID conversationId, SendChatMessageRequest request) {
        PreparedTurn turn = prepareAndPersistUserMessage(userId, conversationId, request);

        RetrievedRepositoryContext retrieved = turn.effectiveRepositoryId() != null
                ? repositoryContextRetriever.retrieveContext(userId, turn.effectiveRepositoryId(), turn.trimmedContent())
                : null;

        List<AiProvider.ChatMessageInput> providerMessages = buildProviderMessages(turn, retrieved);
        List<AiSourceCitation> citations = retrieved != null ? retrieved.citations() : List.of();

        AiProvider.GenerationResult result = turn.provider().generateCompletion(
                turn.apiKey(),
                turn.modelId(),
                turn.customBaseUrl(),
                providerMessages
        );

        PersistedAssistantTurn assistantTurn = persistAssistantReply(
                userId,
                conversationId,
                turn.configurationId(),
                turn.effectiveRepositoryId(),
                turn.repoFullName(),
                turn.provider().getProviderId(),
                result.modelId(),
                result.content(),
                citations
        );

        return new SendMessageResponse(
                assistantTurn.conversation(),
                turn.userMessage(),
                assistantTurn.assistantMessage()
        );
    }

    public SseEmitter streamMessage(UUID userId, UUID conversationId, SendChatMessageRequest request) {
        PreparedTurn turn = prepareAndPersistUserMessage(userId, conversationId, request);

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        AtomicBoolean closed = new AtomicBoolean(false);
        StringBuilder accumulated = new StringBuilder();

        emitter.onCompletion(() -> closed.set(true));
        emitter.onTimeout(() -> {
            closed.set(true);
            emitter.complete();
        });
        emitter.onError(ex -> closed.set(true));

        aiChatExecutor.execute(() -> {
            try {
                RetrievedRepositoryContext retrieved = null;
                if (turn.effectiveRepositoryId() != null) {
                    sendSseEvent(emitter, closed, "retrieving", Map.of(
                            "repositoryId", turn.effectiveRepositoryId()
                    ));
                    retrieved = repositoryContextRetriever.retrieveContext(
                            userId,
                            turn.effectiveRepositoryId(),
                            turn.trimmedContent()
                    );
                }

                final List<AiSourceCitation> citations = retrieved != null ? retrieved.citations() : List.of();
                final boolean contextFound = retrieved != null && retrieved.contextFound();

                Map<String, Object> startPayload = new LinkedHashMap<>();
                startPayload.put("conversation", turn.conversation());
                startPayload.put("userMessage", turn.userMessage());
                startPayload.put("repositoryId", turn.effectiveRepositoryId());
                startPayload.put("contextFound", contextFound);
                startPayload.put("citations", citations);
                sendSseEvent(emitter, closed, "start", startPayload);

                List<AiProvider.ChatMessageInput> providerMessages = buildProviderMessages(turn, retrieved);

                turn.provider().streamCompletion(
                        turn.apiKey(),
                        turn.modelId(),
                        turn.customBaseUrl(),
                        providerMessages,
                        delta -> {
                            if (closed.get() || delta == null || delta.isEmpty()) {
                                return;
                            }
                            accumulated.append(delta);
                            sendSseEvent(emitter, closed, "delta", Map.of("text", delta));
                        },
                        () -> {
                            if (closed.get()) {
                                return;
                            }
                            String finalContent = accumulated.toString();
                            if (finalContent.isBlank()) {
                                sendErrorAndClose(
                                        emitter,
                                        closed,
                                        turn.provider().getDisplayName() + " returned an empty response.",
                                        turn.apiKey()
                                );
                                return;
                            }
                            PersistedAssistantTurn persisted = persistAssistantReply(
                                    userId,
                                    conversationId,
                                    turn.configurationId(),
                                    turn.effectiveRepositoryId(),
                                    turn.repoFullName(),
                                    turn.provider().getProviderId(),
                                    turn.modelId(),
                                    finalContent,
                                    citations
                            );
                            sendSseEvent(emitter, closed, "done", Map.of(
                                    "conversation", persisted.conversation(),
                                    "userMessage", turn.userMessage(),
                                    "assistantMessage", persisted.assistantMessage()
                            ));
                            if (closed.compareAndSet(false, true)) {
                                emitter.complete();
                            }
                        },
                        err -> sendErrorAndClose(emitter, closed, resolveSafeErrorMessage(err, turn.provider()), turn.apiKey())
                );
            } catch (Exception ex) {
                log.warn("Unexpected failure during AI stream setup for conversation {}", conversationId);
                sendErrorAndClose(emitter, closed, resolveSafeErrorMessage(ex, turn.provider()), turn.apiKey());
            }
        });

        return emitter;
    }

    private PreparedTurn prepareAndPersistUserMessage(
            UUID userId,
            UUID conversationId,
            SendChatMessageRequest request
    ) {
        String trimmedContent = request.content() == null ? "" : request.content().trim();
        if (trimmedContent.isEmpty()) {
            throw new BadRequestException("Message content is required");
        }

        // Validate ownership, repository ownership, configuration, and key before persisting the turn
        PreparedTurn result = transactionTemplate.execute(status -> {
            AiConversation conversation = requireOwnedConversation(userId, conversationId);
            AiProviderConfiguration config = resolveConfigurationForTurn(
                    userId,
                    conversation,
                    request.configurationId(),
                    request.providerId()
            );

            UUID effectiveRepoId = request.repositoryId() != null
                    ? request.repositoryId()
                    : conversation.getRepositoryId();
            String repoFullName = null;
            if (effectiveRepoId != null) {
                CodeRepository ownedRepo = requireOwnedRepository(userId, effectiveRepoId);
                repoFullName = ownedRepo.getFullName();
            }

            AiProvider provider = providerRegistry.getRequired(config.getProviderId());
            String validatedCustomUrl = provider.requiresCustomBaseUrl()
                    ? endpointValidator.validateAndNormalize(config.getCustomBaseUrl())
                    : null;
            String apiKey = resolveApiKey(config, provider, request.sessionApiKey());

            // Load recent completed history BEFORE inserting the current user message (bounded by MAX_HISTORY_CHARS)
            List<AiMessage> recentReversed = messageRepository.findByConversationIdAndStatusOrderByCreatedAtDesc(
                    conversationId,
                    AiMessageStatus.COMPLETED,
                    PageRequest.of(0, MAX_CONTEXT_MESSAGES - 1)
            );
            List<AiProvider.ChatMessageInput> boundedNewestFirst = new ArrayList<>(recentReversed.size());
            int historyChars = 0;
            for (AiMessage msg : recentReversed) {
                String msgContent = msg.getContent() != null ? msg.getContent() : "";
                if (boundedNewestFirst.size() >= 2 && historyChars + msgContent.length() > MAX_HISTORY_CHARS) {
                    break;
                }
                boundedNewestFirst.add(new AiProvider.ChatMessageInput(toProviderRole(msg.getRole()), msgContent));
                historyChars += msgContent.length();
            }
            List<AiProvider.ChatMessageInput> priorHistory = new ArrayList<>(boundedNewestFirst.size());
            for (int i = boundedNewestFirst.size() - 1; i >= 0; i--) {
                priorHistory.add(boundedNewestFirst.get(i));
            }

            Instant now = Instant.now();
            AiMessage userMessage = new AiMessage();
            userMessage.setConversation(conversation);
            userMessage.setRole(AiMessageRole.USER);
            userMessage.setContent(trimmedContent);
            userMessage.setProviderId(config.getProviderId());
            userMessage.setModelId(config.getSelectedModelId());
            userMessage.setRepositoryId(effectiveRepoId);
            userMessage.setStatus(AiMessageStatus.COMPLETED);
            AiMessage savedUserMessage = messageRepository.save(userMessage);

            if (DEFAULT_CONVERSATION_TITLE.equals(conversation.getTitle()) && conversation.getMessageCount() == 0) {
                conversation.setTitle(deriveTitleFromPrompt(trimmedContent));
            }
            conversation.setConfigurationId(config.getId());
            conversation.setRepositoryId(effectiveRepoId);
            conversation.setProviderId(config.getProviderId());
            conversation.setModelId(config.getSelectedModelId());
            conversation.setMessageCount(conversation.getMessageCount() + 1);
            conversation.setLastMessageAt(now);
            conversation.setUpdatedAt(now);
            AiConversation savedConversation = conversationRepository.save(conversation);

            return new PreparedTurn(
                    toConversationResponse(savedConversation, repoFullName),
                    toMessageResponse(savedUserMessage),
                    config.getId(),
                    effectiveRepoId,
                    repoFullName,
                    trimmedContent,
                    provider,
                    config.getSelectedModelId(),
                    validatedCustomUrl,
                    apiKey,
                    List.copyOf(priorHistory)
            );
        });

        if (result == null) {
            throw new IllegalStateException("Failed to initialize chat turn");
        }
        return result;
    }

    private List<AiProvider.ChatMessageInput> buildProviderMessages(
            PreparedTurn turn,
            RetrievedRepositoryContext retrieved
    ) {
        List<AiProvider.ChatMessageInput> messages = new ArrayList<>(turn.priorHistory().size() + 2);
        if (retrieved != null) {
            messages.add(new AiProvider.ChatMessageInput("system", retrieved.systemPrompt()));
        }
        messages.addAll(turn.priorHistory());

        String finalUserPrompt = (retrieved != null && retrieved.contextFound())
                ? retrieved.contextBlock() + "\n\nUSER_QUESTION:\n" + turn.trimmedContent()
                : turn.trimmedContent();
        messages.add(new AiProvider.ChatMessageInput("user", finalUserPrompt));
        return messages;
    }

    private PersistedAssistantTurn persistAssistantReply(
            UUID userId,
            UUID conversationId,
            UUID configurationId,
            UUID repositoryId,
            String repoFullName,
            AiProviderId providerId,
            String modelId,
            String content,
            List<AiSourceCitation> citations
    ) {
        String serializedCitations = serializeCitations(citations);
        PersistedAssistantTurn persisted = transactionTemplate.execute(status -> {
            AiConversation conversation = requireOwnedConversation(userId, conversationId);
            Instant now = Instant.now();

            AiMessage assistantMessage = new AiMessage();
            assistantMessage.setConversation(conversation);
            assistantMessage.setRole(AiMessageRole.ASSISTANT);
            assistantMessage.setContent(content);
            assistantMessage.setProviderId(providerId);
            assistantMessage.setModelId(modelId);
            assistantMessage.setRepositoryId(repositoryId);
            assistantMessage.setCitationsJson(serializedCitations);
            assistantMessage.setStatus(AiMessageStatus.COMPLETED);
            AiMessage savedAssistant = messageRepository.save(assistantMessage);

            conversation.setConfigurationId(configurationId);
            conversation.setProviderId(providerId);
            conversation.setModelId(modelId);
            conversation.setMessageCount(conversation.getMessageCount() + 1);
            conversation.setLastMessageAt(now);
            conversation.setUpdatedAt(now);
            AiConversation savedConversation = conversationRepository.save(conversation);

            String resolvedRepoName = (Objects.equals(savedConversation.getRepositoryId(), repositoryId))
                    ? repoFullName
                    : lookupRepoFullName(userId, savedConversation.getRepositoryId());

            return new PersistedAssistantTurn(
                    toConversationResponse(savedConversation, resolvedRepoName),
                    toMessageResponse(savedAssistant)
            );
        });

        if (persisted == null) {
            throw new IllegalStateException("Failed to persist assistant response");
        }
        return persisted;
    }

    private AiConversation requireOwnedConversation(UUID userId, UUID conversationId) {
        return conversationRepository.findByIdAndUserId(conversationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
    }

    private CodeRepository requireOwnedRepository(UUID userId, UUID repositoryId) {
        return codeRepositoryRepository.findByIdAndUserId(repositoryId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Repository not found"));
    }

    private String lookupRepoFullName(UUID userId, UUID repositoryId) {
        if (repositoryId == null) {
            return null;
        }
        return codeRepositoryRepository.findByIdAndUserId(repositoryId, userId)
                .map(CodeRepository::getFullName)
                .orElse(null);
    }

    private String resolveRepoFullName(UUID repositoryId, Map<UUID, String> repoNames) {
        return repositoryId != null ? repoNames.get(repositoryId) : null;
    }

    private AiProviderConfiguration resolveConfigurationForCreate(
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

    private AiProviderConfiguration resolveConfigurationForTurn(
            UUID userId,
            AiConversation conversation,
            UUID requestedConfigId,
            AiProviderId requestedProviderId
    ) {
        if (requestedConfigId != null) {
            return configurationRepository.findByIdAndUserId(requestedConfigId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("AI provider configuration not found"));
        }
        if (requestedProviderId != null) {
            return configurationRepository.findByUserIdAndProviderId(userId, requestedProviderId)
                    .orElseThrow(() -> new BadRequestException(
                            "No configuration found for " + providerRegistry.getRequired(requestedProviderId).getDisplayName()
                                    + ". Configure it in AI Settings first."
                    ));
        }
        if (conversation.getConfigurationId() != null) {
            Optional<AiProviderConfiguration> byId =
                    configurationRepository.findByIdAndUserId(conversation.getConfigurationId(), userId);
            if (byId.isPresent()) {
                return byId.get();
            }
        }
        return configurationRepository.findByUserIdAndProviderId(userId, conversation.getProviderId())
                .orElseThrow(() -> new BadRequestException(
                        "The AI provider configured for this conversation is no longer available. "
                                + "Select another configured provider or add it in AI Settings."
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
                            + ". Enter your session key in memory to continue."
            );
        }
        return sessionApiKey.trim();
    }

    private String serializeCitations(List<AiSourceCitation> citations) {
        if (citations == null || citations.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(citations);
        } catch (IOException ex) {
            log.warn("Unable to serialize AI citations cleanly: {}", ex.getMessage());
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

    private void sendSseEvent(SseEmitter emitter, AtomicBoolean closed, String eventName, Object payload) {
        if (closed.get()) {
            return;
        }
        try {
            emitter.send(SseEmitter.event()
                    .name(eventName)
                    .data(payload, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException ex) {
            closed.set(true);
        }
    }

    private void sendErrorAndClose(SseEmitter emitter, AtomicBoolean closed, String message, String apiKey) {
        String safeMessage = sanitizeErrorMessage(message, apiKey);
        if (!closed.get()) {
            sendSseEvent(emitter, closed, "error", Map.of("message", safeMessage));
        }
        if (closed.compareAndSet(false, true)) {
            emitter.complete();
        }
    }

    private String resolveSafeErrorMessage(Throwable err, AiProvider provider) {
        if (err instanceof ExternalServiceException external) {
            return external.getMessage();
        }
        if (err instanceof BadRequestException badReq) {
            return badReq.getMessage();
        }
        if (err instanceof ResourceNotFoundException notFound) {
            return notFound.getMessage();
        }
        return provider.getDisplayName() + " failed while generating a response. Please try again.";
    }

    private String sanitizeErrorMessage(String message, String apiKey) {
        String base = (message == null || message.isBlank())
                ? "AI provider failed while generating a response."
                : message;
        if (apiKey != null && !apiKey.isBlank()) {
            return base.replace(apiKey, "[REDACTED]");
        }
        return base;
    }

    private String toProviderRole(AiMessageRole role) {
        return switch (role) {
            case ASSISTANT -> "assistant";
            case SYSTEM -> "system";
            case USER -> "user";
        };
    }

    private String normalizeTitle(String rawTitle) {
        if (rawTitle == null || rawTitle.isBlank()) {
            return DEFAULT_CONVERSATION_TITLE;
        }
        String collapsed = rawTitle.trim().replaceAll("\\s+", " ");
        return collapsed.length() > 200 ? collapsed.substring(0, 200) : collapsed;
    }

    private String deriveTitleFromPrompt(String prompt) {
        String collapsed = prompt.replaceAll("\\s+", " ").trim();
        if (collapsed.length() <= 60) {
            return collapsed;
        }
        return collapsed.substring(0, 57).trim() + "...";
    }

    private AiConversationResponse toConversationResponse(AiConversation conversation, String repositoryFullName) {
        return new AiConversationResponse(
                conversation.getId(),
                conversation.getConfigurationId(),
                conversation.getRepositoryId(),
                repositoryFullName,
                conversation.getProviderId(),
                conversation.getModelId(),
                conversation.getTitle(),
                conversation.getMessageCount(),
                conversation.getCreatedAt(),
                conversation.getUpdatedAt(),
                conversation.getLastMessageAt()
        );
    }

    private AiMessageResponse toMessageResponse(AiMessage message) {
        return new AiMessageResponse(
                message.getId(),
                message.getConversation().getId(),
                message.getRole(),
                message.getContent(),
                message.getProviderId(),
                message.getModelId(),
                message.getStatus(),
                message.getErrorMessage(),
                message.getRepositoryId(),
                deserializeCitations(message.getCitationsJson()),
                message.getCreatedAt()
        );
    }

    private record PreparedTurn(
            AiConversationResponse conversation,
            AiMessageResponse userMessage,
            UUID configurationId,
            UUID effectiveRepositoryId,
            String repoFullName,
            String trimmedContent,
            AiProvider provider,
            String modelId,
            String customBaseUrl,
            String apiKey,
            List<AiProvider.ChatMessageInput> priorHistory
    ) {
    }

    private record PersistedAssistantTurn(
            AiConversationResponse conversation,
            AiMessageResponse assistantMessage
    ) {
    }
}
