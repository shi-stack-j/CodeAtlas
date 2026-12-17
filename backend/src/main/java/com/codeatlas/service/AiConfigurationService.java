package com.codeatlas.service;

import com.codeatlas.ai.AiProvider;
import com.codeatlas.ai.AiProviderRegistry;
import com.codeatlas.ai.CustomEndpointValidator;
import com.codeatlas.dto.AiConfigurationRequest;
import com.codeatlas.dto.AiConfigurationResponse;
import com.codeatlas.entity.*;
import com.codeatlas.exception.BadRequestException;
import com.codeatlas.exception.ConflictException;
import com.codeatlas.exception.ResourceNotFoundException;
import com.codeatlas.repository.AiProviderConfigurationRepository;
import com.codeatlas.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Manages user-owned AI provider configurations and AES-256-GCM saved credentials.
 * Session-only API keys are explicitly rejected from persistence.
 */
@Service
public class AiConfigurationService {

    private final AiProviderConfigurationRepository configurationRepository;
    private final UserRepository userRepository;
    private final AiProviderRegistry providerRegistry;
    private final CustomEndpointValidator endpointValidator;
    private final AiCredentialEncryptionService encryptionService;

    public AiConfigurationService(
            AiProviderConfigurationRepository configurationRepository,
            UserRepository userRepository,
            AiProviderRegistry providerRegistry,
            CustomEndpointValidator endpointValidator,
            AiCredentialEncryptionService encryptionService
    ) {
        this.configurationRepository = configurationRepository;
        this.userRepository = userRepository;
        this.providerRegistry = providerRegistry;
        this.endpointValidator = endpointValidator;
        this.encryptionService = encryptionService;
    }

    @Transactional(readOnly = true)
    public List<AiConfigurationResponse> listUserConfigurations(UUID userId) {
        return configurationRepository.findAllByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public AiConfigurationResponse createConfiguration(UUID userId, AiConfigurationRequest request) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("Authenticated user account was not found");
        }
        User user = userRepository.getReferenceById(userId);

        AiProvider provider = providerRegistry.getRequired(request.providerId());

        if (configurationRepository.existsByUserIdAndProviderId(userId, request.providerId())) {
            throw new ConflictException("A configuration for " + provider.getDisplayName() + " already exists");
        }

        String normalizedCustomUrl = validateCustomUrl(provider, request.customBaseUrl());

        AiProviderConfiguration entity = new AiProviderConfiguration();
        entity.setUser(user);
        entity.setProviderId(request.providerId());
        entity.setSelectedModelId(request.selectedModelId());
        entity.setCredentialMode(request.credentialMode());
        entity.setCustomBaseUrl(normalizedCustomUrl);
        entity.setConnectionStatus(ConnectionStatus.NOT_TESTED);

        if (request.credentialMode() == CredentialMode.SAVED) {
            if (request.apiKey() == null || request.apiKey().isBlank()) {
                throw new BadRequestException("API key is required when saving credentials");
            }
            AiCredentialEncryptionService.EncryptedCredential encrypted =
                    encryptionService.encrypt(request.apiKey());
            entity.setEncryptedApiKey(encrypted.ciphertextBase64());
            entity.setEncryptionIv(encrypted.ivBase64());
            entity.setMaskedApiKey(encrypted.maskedKey());
        } else {
            // Session-only mode: never persist any credential in MySQL
            entity.clearStoredCredential();
        }

        AiProviderConfiguration saved = configurationRepository.save(entity);
        return toResponse(saved);
    }

    @Transactional
    public AiConfigurationResponse updateConfiguration(
            UUID userId,
            UUID configurationId,
            AiConfigurationRequest request
    ) {
        AiProviderConfiguration entity = configurationRepository.findByIdAndUserId(configurationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("AI provider configuration was not found"));

        if (entity.getProviderId() != request.providerId()) {
            throw new BadRequestException("Provider type cannot be changed on an existing configuration");
        }

        AiProvider provider = providerRegistry.getRequired(request.providerId());
        String normalizedCustomUrl = validateCustomUrl(provider, request.customBaseUrl());

        entity.setSelectedModelId(request.selectedModelId());
        entity.setCredentialMode(request.credentialMode());
        entity.setCustomBaseUrl(normalizedCustomUrl);

        if (request.credentialMode() == CredentialMode.SAVED) {
            if (request.apiKey() != null && !request.apiKey().isBlank()) {
                AiCredentialEncryptionService.EncryptedCredential encrypted =
                        encryptionService.encrypt(request.apiKey());
                entity.setEncryptedApiKey(encrypted.ciphertextBase64());
                entity.setEncryptionIv(encrypted.ivBase64());
                entity.setMaskedApiKey(encrypted.maskedKey());
                entity.setConnectionStatus(ConnectionStatus.NOT_TESTED);
                entity.setLastTestMessage(null);
            } else if (entity.getEncryptedApiKey() == null) {
                throw new BadRequestException("API key is required when switching to Saved credential mode");
            }
        } else {
            // Switching to or updating SESSION_ONLY must wipe any previously saved encrypted key
            entity.clearStoredCredential();
        }

        AiProviderConfiguration saved = configurationRepository.save(entity);
        return toResponse(saved);
    }

    @Transactional
    public void deleteConfiguration(UUID userId, UUID configurationId) {
        AiProviderConfiguration entity = configurationRepository.findByIdAndUserId(configurationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("AI provider configuration was not found"));
        configurationRepository.delete(entity);
    }

    private String validateCustomUrl(AiProvider provider, String customBaseUrl) {
        if (provider.requiresCustomBaseUrl()) {
            return endpointValidator.validateAndNormalize(customBaseUrl);
        }
        return null;
    }

    private AiConfigurationResponse toResponse(AiProviderConfiguration config) {
        String displayName = providerRegistry.getRequired(config.getProviderId()).getDisplayName();
        return AiConfigurationResponse.from(config, displayName);
    }
}
