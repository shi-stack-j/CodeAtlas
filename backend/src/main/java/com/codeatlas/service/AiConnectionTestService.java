package com.codeatlas.service;

import com.codeatlas.ai.AiProvider;
import com.codeatlas.ai.AiProviderRegistry;
import com.codeatlas.ai.CustomEndpointValidator;
import com.codeatlas.dto.TestAiProviderRequest;
import com.codeatlas.dto.TestAiProviderResponse;
import com.codeatlas.entity.AiProviderConfiguration;
import com.codeatlas.entity.ConnectionStatus;
import com.codeatlas.entity.CredentialMode;
import com.codeatlas.exception.BadRequestException;
import com.codeatlas.exception.ResourceNotFoundException;
import com.codeatlas.repository.AiProviderConfigurationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;

/**
 * Tests live AI provider connectivity using either a temporary in-memory session key
 * or a decrypted saved key owned by the authenticated user.
 */
@Service
public class AiConnectionTestService {

    private final AiProviderConfigurationRepository configurationRepository;
    private final AiProviderRegistry providerRegistry;
    private final AiCredentialEncryptionService encryptionService;
    private final CustomEndpointValidator endpointValidator;
    private final TransactionTemplate transactionTemplate;

    public AiConnectionTestService(
            AiProviderConfigurationRepository configurationRepository,
            AiProviderRegistry providerRegistry,
            AiCredentialEncryptionService encryptionService,
            CustomEndpointValidator endpointValidator,
            TransactionTemplate transactionTemplate
    ) {
        this.configurationRepository = configurationRepository;
        this.providerRegistry = providerRegistry;
        this.encryptionService = encryptionService;
        this.endpointValidator = endpointValidator;
        this.transactionTemplate = transactionTemplate;
    }

    public TestAiProviderResponse testConnection(UUID userId, TestAiProviderRequest request) {
        AiProvider provider = providerRegistry.getRequired(request.providerId());

        String effectiveCustomUrl = provider.requiresCustomBaseUrl()
                ? endpointValidator.validateAndNormalize(request.customBaseUrl())
                : null;

        AiProviderConfiguration existingConfig = null;
        if (request.configurationId() != null) {
            existingConfig = configurationRepository.findByIdAndUserId(request.configurationId(), userId)
                    .orElseThrow(() -> new ResourceNotFoundException("AI provider configuration was not found"));
            if (existingConfig.getProviderId() != request.providerId()) {
                throw new BadRequestException("Configuration does not match selected provider");
            }
        }

        String effectiveApiKey = resolveEffectiveKey(request, existingConfig);
        AiProvider.ProviderTestResult result = provider.testConnection(
                effectiveApiKey,
                request.selectedModelId(),
                effectiveCustomUrl
        );

        String sanitizedMessage = sanitizeMessage(result.message(), effectiveApiKey);
        ConnectionStatus nextStatus = result.success() ? ConnectionStatus.CONNECTED : ConnectionStatus.FAILED;
        Instant testedAt = Instant.now();

        if (existingConfig != null) {
            UUID configId = existingConfig.getId();
            transactionTemplate.executeWithoutResult(tx ->
                    configurationRepository.findByIdAndUserId(configId, userId).ifPresent(config -> {
                        config.setConnectionStatus(nextStatus);
                        config.setLastTestMessage(truncate(sanitizedMessage, 500));
                        config.setLastTestedAt(testedAt);
                        configurationRepository.save(config);
                    })
            );
        }

        return new TestAiProviderResponse(
                result.success(),
                nextStatus.name(),
                result.code(),
                sanitizedMessage,
                testedAt
        );
    }

    private String resolveEffectiveKey(TestAiProviderRequest request, AiProviderConfiguration existingConfig) {
        if (request.apiKey() != null && !request.apiKey().isBlank()) {
            return request.apiKey().trim();
        }

        if (request.credentialMode() == CredentialMode.SAVED
                && existingConfig != null
                && existingConfig.getCredentialMode() == CredentialMode.SAVED
                && existingConfig.getEncryptedApiKey() != null) {
            return encryptionService.decrypt(
                    existingConfig.getEncryptedApiKey(),
                    existingConfig.getEncryptionIv()
            );
        }

        throw new BadRequestException("Enter an API key to test connectivity");
    }

    private static String sanitizeMessage(String message, String secretKey) {
        if (message == null) return "Connection test completed.";
        if (secretKey == null || secretKey.isBlank()) return message;
        return message.replace(secretKey, "[REDACTED]");
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) return null;
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
