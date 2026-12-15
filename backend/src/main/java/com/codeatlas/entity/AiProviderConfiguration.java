package com.codeatlas.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * User-owned AI provider configuration with optional AES-256-GCM encrypted credentials.
 * Session-only credentials are never stored in this entity.
 */
@Entity
@Table(
        name = "ai_provider_configurations",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_ai_config_user_provider", columnNames = {"user_id", "provider_id"})
        },
        indexes = {
                @Index(name = "idx_ai_config_user_id", columnList = "user_id")
        }
)
public class AiProviderConfiguration {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_ai_config_user"))
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider_id", nullable = false, length = 40)
    private AiProviderId providerId;

    @Column(name = "selected_model_id", nullable = false, length = 150)
    private String selectedModelId;

    @Enumerated(EnumType.STRING)
    @Column(name = "credential_mode", nullable = false, length = 30)
    private CredentialMode credentialMode;

    @Column(name = "custom_base_url", length = 500)
    private String customBaseUrl;

    @Column(name = "encrypted_api_key", columnDefinition = "TEXT")
    private String encryptedApiKey;

    @Column(name = "encryption_iv", length = 64)
    private String encryptionIv;

    @Column(name = "masked_api_key", length = 64)
    private String maskedApiKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "connection_status", nullable = false, length = 40)
    private ConnectionStatus connectionStatus = ConnectionStatus.NOT_TESTED;

    @Column(name = "last_test_message", length = 500)
    private String lastTestMessage;

    @Column(name = "last_tested_at")
    private Instant lastTestedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.connectionStatus == null) {
            this.connectionStatus = ConnectionStatus.NOT_TESTED;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void clearStoredCredential() {
        this.encryptedApiKey = null;
        this.encryptionIv = null;
        this.maskedApiKey = null;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public AiProviderId getProviderId() { return providerId; }
    public void setProviderId(AiProviderId providerId) { this.providerId = providerId; }
    public String getSelectedModelId() { return selectedModelId; }
    public void setSelectedModelId(String selectedModelId) { this.selectedModelId = selectedModelId; }
    public CredentialMode getCredentialMode() { return credentialMode; }
    public void setCredentialMode(CredentialMode credentialMode) { this.credentialMode = credentialMode; }
    public String getCustomBaseUrl() { return customBaseUrl; }
    public void setCustomBaseUrl(String customBaseUrl) { this.customBaseUrl = customBaseUrl; }
    public String getEncryptedApiKey() { return encryptedApiKey; }
    public void setEncryptedApiKey(String encryptedApiKey) { this.encryptedApiKey = encryptedApiKey; }
    public String getEncryptionIv() { return encryptionIv; }
    public void setEncryptionIv(String encryptionIv) { this.encryptionIv = encryptionIv; }
    public String getMaskedApiKey() { return maskedApiKey; }
    public void setMaskedApiKey(String maskedApiKey) { this.maskedApiKey = maskedApiKey; }
    public ConnectionStatus getConnectionStatus() { return connectionStatus; }
    public void setConnectionStatus(ConnectionStatus connectionStatus) { this.connectionStatus = connectionStatus; }
    public String getLastTestMessage() { return lastTestMessage; }
    public void setLastTestMessage(String lastTestMessage) { this.lastTestMessage = lastTestMessage; }
    public Instant getLastTestedAt() { return lastTestedAt; }
    public void setLastTestedAt(Instant lastTestedAt) { this.lastTestedAt = lastTestedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
