package com.codeatlas.service;

import com.codeatlas.entity.User;
import com.codeatlas.entity.UserRecoveryCode;
import com.codeatlas.repository.UserRecoveryCodeRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Generates, hashes, verifies, and invalidates single-use backup recovery codes.
 * Plaintext codes are returned once on creation and never stored in the database.
 */
@Service
public class RecoveryCodeService {

    private static final char[] CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final int CODE_SEGMENT_LENGTH = 4;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRecoveryCodeRepository recoveryCodeRepository;
    private final int codeCount;

    public RecoveryCodeService(
            UserRecoveryCodeRepository recoveryCodeRepository,
            @Value("${app.totp.recovery-code-count:10}") int codeCount
    ) {
        this.recoveryCodeRepository = recoveryCodeRepository;
        this.codeCount = Math.max(6, Math.min(20, codeCount));
    }

    /**
     * Deletes any previous recovery codes for the user and persists freshly hashed ones.
     */
    @Transactional
    public List<String> generateAndReplaceForUser(User user) {
        recoveryCodeRepository.deleteAllByUserId(user.getId());

        List<String> plaintextCodes = new ArrayList<>(codeCount);
        List<UserRecoveryCode> entities = new ArrayList<>(codeCount);
        Instant now = Instant.now();

        for (int i = 0; i < codeCount; i++) {
            String formatted = generateFormattedCode();
            plaintextCodes.add(formatted);

            UserRecoveryCode entity = new UserRecoveryCode();
            entity.setUser(user);
            entity.setCodeHash(hashCode(user.getId(), normalizeCode(formatted)));
            entity.setUsed(false);
            entity.setUsedAt(null);
            entities.add(entity);
        }

        recoveryCodeRepository.saveAllAndFlush(entities);
        return List.copyOf(plaintextCodes);
    }

    /**
     * Verifies and atomically consumes a single-use recovery code.
     */
    @Transactional
    public boolean verifyAndConsume(User user, String rawCode) {
        String normalized = normalizeCode(rawCode);
        if (normalized.length() != CODE_SEGMENT_LENGTH * 2) {
            return false;
        }

        String codeHash = hashCode(user.getId(), normalized);
        Optional<UserRecoveryCode> match =
                recoveryCodeRepository.findUnusedByUserIdAndCodeHashForUpdate(user.getId(), codeHash);
        if (match.isEmpty()) {
            return false;
        }

        UserRecoveryCode entity = match.get();
        entity.setUsed(true);
        entity.setUsedAt(Instant.now());
        recoveryCodeRepository.saveAndFlush(entity);
        return true;
    }

    @Transactional
    public void invalidateAllForUser(UUID userId) {
        recoveryCodeRepository.deleteAllByUserId(userId);
    }

    @Transactional(readOnly = true)
    public long countRemaining(UUID userId) {
        return recoveryCodeRepository.countByUserIdAndUsedFalse(userId);
    }

    private static String generateFormattedCode() {
        StringBuilder sb = new StringBuilder(CODE_SEGMENT_LENGTH * 2 + 1);
        for (int i = 0; i < CODE_SEGMENT_LENGTH * 2; i++) {
            if (i == CODE_SEGMENT_LENGTH) {
                sb.append('-');
            }
            sb.append(CODE_ALPHABET[SECURE_RANDOM.nextInt(CODE_ALPHABET.length)]);
        }
        return sb.toString();
    }

    private static String normalizeCode(String rawCode) {
        if (rawCode == null) {
            return "";
        }
        return rawCode.replaceAll("[\\s-]+", "").trim().toUpperCase(Locale.ROOT);
    }

    private static String hashCode(UUID userId, String normalizedCode) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String material = userId + ":" + normalizedCode;
            byte[] hashed = digest.digest(material.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }
}
