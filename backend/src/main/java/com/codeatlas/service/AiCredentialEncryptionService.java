package com.codeatlas.service;

import com.codeatlas.exception.CredentialConfigurationException;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Encrypts and decrypts user-supplied AI provider API keys using AES-256-GCM
 * with a unique random 96-bit IV per encryption operation.
 */
@Service
public class AiCredentialEncryptionService {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int KEY_BYTES = 32;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final SecretKey secretKey;
    private final String configurationError;
    private final String appPhase;

    public AiCredentialEncryptionService(
            @Value("${app.ai.credential-encryption-key:}") String base64Key,
            @Value("${app.phase:development}") String appPhase
    ) {
        this.appPhase = appPhase;
        if (base64Key == null || base64Key.isBlank()) {
            this.secretKey = null;
            this.configurationError =
                    "Credential encryption is not configured. Set CODEATLAS_CREDENTIAL_ENCRYPTION_KEY to a valid 256-bit Base64 key.";
            return;
        }

        SecretKey parsedKey = null;
        String error = null;
        try {
            byte[] decoded = Base64.getDecoder().decode(base64Key.trim());
            if (decoded.length != KEY_BYTES) {
                error = "Invalid CODEATLAS_CREDENTIAL_ENCRYPTION_KEY length; expected a 256-bit (32-byte) Base64 key.";
            } else {
                parsedKey = new SecretKeySpec(decoded, "AES");
            }
        } catch (IllegalArgumentException ex) {
            error = "Invalid CODEATLAS_CREDENTIAL_ENCRYPTION_KEY format; expected valid Base64.";
        }

        this.secretKey = parsedKey;
        this.configurationError = error;
    }

    @PostConstruct
    public void validateStartupConfiguration() {
        boolean isProductionPhase = "production".equalsIgnoreCase(appPhase);
        if (isProductionPhase && (secretKey == null || configurationError != null)) {
            String message = configurationError != null ? configurationError : "Credential encryption is not configured for production.";
            throw new IllegalStateException("Production startup failed: " + message);
        }
    }

    public record EncryptedCredential(String ciphertextBase64, String ivBase64, String maskedKey) {
    }

    public EncryptedCredential encrypt(String rawApiKey) {
        SecretKey key = requireKey();
        if (rawApiKey == null || rawApiKey.isBlank()) {
            throw new IllegalArgumentException("API key cannot be blank");
        }

        String trimmed = rawApiKey.trim();
        byte[] iv = new byte[IV_BYTES];
        SECURE_RANDOM.nextBytes(iv);

        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(trimmed.getBytes(StandardCharsets.UTF_8));

            return new EncryptedCredential(
                    Base64.getEncoder().encodeToString(encrypted),
                    Base64.getEncoder().encodeToString(iv),
                    maskApiKey(trimmed)
            );
        } catch (GeneralSecurityException ex) {
            throw new CredentialConfigurationException("Failed to encrypt API credential");
        }
    }

    public String decrypt(String ciphertextBase64, String ivBase64) {
        SecretKey key = requireKey();
        if (ciphertextBase64 == null || ivBase64 == null) {
            throw new CredentialConfigurationException("Stored credential data is incomplete");
        }

        try {
            byte[] ciphertext = Base64.getDecoder().decode(ciphertextBase64);
            byte[] iv = Base64.getDecoder().decode(ivBase64);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] plain = cipher.doFinal(ciphertext);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new CredentialConfigurationException("Failed to decrypt stored API credential");
        }
    }

    public static String maskApiKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            return "••••••••";
        }
        String trimmed = rawKey.trim();
        if (trimmed.length() <= 4) {
            return "••••••••";
        }
        return "••••••••••••" + trimmed.substring(trimmed.length() - 4);
    }

    private SecretKey requireKey() {
        if (secretKey == null) {
            throw new CredentialConfigurationException(configurationError);
        }
        return secretKey;
    }
}
