package com.codeatlas.service;

import com.codeatlas.exception.CredentialConfigurationException;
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
 * Encrypts and decrypts TOTP Base32 secrets at rest using AES-256-GCM
 * with a unique random 96-bit IV per encryption operation.
 */
@Service
public class TotpEncryptionService {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int KEY_BYTES = 32;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final SecretKey secretKey;
    private final String configurationError;

    public TotpEncryptionService(@Value("${app.totp.encryption-key:}") String base64Key) {
        if (base64Key == null || base64Key.isBlank()) {
            this.secretKey = null;
            this.configurationError =
                    "Authenticator encryption is not configured. Set CODEATLAS_TOTP_ENCRYPTION_KEY to a valid 256-bit Base64 key.";
            return;
        }

        SecretKey parsedKey = null;
        String error = null;
        try {
            byte[] decoded = Base64.getDecoder().decode(base64Key.trim());
            if (decoded.length != KEY_BYTES) {
                error = "Invalid CODEATLAS_TOTP_ENCRYPTION_KEY length; expected a 256-bit (32-byte) Base64 key.";
            } else {
                parsedKey = new SecretKeySpec(decoded, "AES");
            }
        } catch (IllegalArgumentException ex) {
            error = "Invalid CODEATLAS_TOTP_ENCRYPTION_KEY format; expected valid Base64.";
        }

        this.secretKey = parsedKey;
        this.configurationError = error;
    }

    public record EncryptedSecret(String ciphertextBase64, String ivBase64) {
    }

    public void validateConfigured() {
        requireKey();
    }

    public EncryptedSecret encrypt(String rawSecret) {
        SecretKey key = requireKey();
        if (rawSecret == null || rawSecret.isBlank()) {
            throw new IllegalArgumentException("TOTP secret cannot be blank");
        }

        byte[] iv = new byte[IV_BYTES];
        SECURE_RANDOM.nextBytes(iv);

        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(rawSecret.trim().getBytes(StandardCharsets.UTF_8));
            return new EncryptedSecret(
                    Base64.getEncoder().encodeToString(encrypted),
                    Base64.getEncoder().encodeToString(iv)
            );
        } catch (GeneralSecurityException ex) {
            throw new CredentialConfigurationException("Failed to encrypt authenticator secret");
        }
    }

    public String decrypt(String ciphertextBase64, String ivBase64) {
        SecretKey key = requireKey();
        if (ciphertextBase64 == null || ivBase64 == null) {
            throw new CredentialConfigurationException("Stored authenticator secret is incomplete");
        }

        try {
            byte[] ciphertext = Base64.getDecoder().decode(ciphertextBase64);
            byte[] iv = Base64.getDecoder().decode(ivBase64);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] plain = cipher.doFinal(ciphertext);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new CredentialConfigurationException("Failed to decrypt stored authenticator secret");
        }
    }

    private SecretKey requireKey() {
        if (secretKey == null) {
            throw new CredentialConfigurationException(configurationError);
        }
        return secretKey;
    }
}
