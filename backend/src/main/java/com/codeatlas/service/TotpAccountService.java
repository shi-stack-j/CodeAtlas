package com.codeatlas.service;

import com.codeatlas.dto.RecoveryCodesResponse;
import com.codeatlas.dto.TotpActionAuthRequest;
import com.codeatlas.dto.TotpActivationResponse;
import com.codeatlas.dto.TotpSetupResponse;
import com.codeatlas.dto.TotpStatusResponse;
import com.codeatlas.entity.User;
import com.codeatlas.exception.BadRequestException;
import com.codeatlas.exception.ConflictException;
import com.codeatlas.exception.ResourceNotFoundException;
import com.codeatlas.exception.TooManyRequestsException;
import com.codeatlas.exception.UnauthorizedException;
import com.codeatlas.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Manages optional Google Authenticator setup, activation, replacement, disabling,
 * and backup recovery code regeneration for authenticated dashboard users.
 */
@Service
public class TotpAccountService {

    private static final long LOCKOUT_SECONDS = 900L;

    private final UserRepository userRepository;
    private final TotpService totpService;
    private final TotpEncryptionService totpEncryptionService;
    private final RecoveryCodeService recoveryCodeService;
    private final PasswordEncoder passwordEncoder;
    private final int maxVerifyAttempts;

    public TotpAccountService(
            UserRepository userRepository,
            TotpService totpService,
            TotpEncryptionService totpEncryptionService,
            RecoveryCodeService recoveryCodeService,
            PasswordEncoder passwordEncoder,
            @Value("${app.totp.max-verify-attempts:5}") int maxVerifyAttempts
    ) {
        this.userRepository = userRepository;
        this.totpService = totpService;
        this.totpEncryptionService = totpEncryptionService;
        this.recoveryCodeService = recoveryCodeService;
        this.passwordEncoder = passwordEncoder;
        this.maxVerifyAttempts = Math.max(1, maxVerifyAttempts);
    }

    @Transactional(readOnly = true)
    public TotpStatusResponse getStatus(UUID userId) {
        User user = findUser(userId);
        long remainingCodes = user.isTotpEnabled()
                ? recoveryCodeService.countRemaining(userId)
                : 0L;
        return new TotpStatusResponse(user.isTotpEnabled(), remainingCodes);
    }

    @Transactional
    public TotpSetupResponse beginSetup(UUID userId) {
        totpEncryptionService.validateConfigured();
        User user = findUserForUpdate(userId);
        if (user.isTotpEnabled()) {
            throw new ConflictException("Google Authenticator is already enabled. Use Replace Authenticator instead.");
        }

        String rawSecret = totpService.generateSecret();
        TotpEncryptionService.EncryptedSecret encrypted = totpEncryptionService.encrypt(rawSecret);
        user.setTotpPendingSecretCiphertext(encrypted.ciphertextBase64());
        user.setTotpPendingSecretIv(encrypted.ivBase64());
        userRepository.saveAndFlush(user);

        String qrDataUri = totpService.generateQrDataUri(user.getEmail(), rawSecret);
        return new TotpSetupResponse(
                qrDataUri,
                rawSecret,
                totpService.getIssuer(),
                "Scan the QR code with Google Authenticator and enter the 6-digit code to activate."
        );
    }

    @Transactional(noRollbackFor = {UnauthorizedException.class, TooManyRequestsException.class})
    public TotpActivationResponse activateSetup(UUID userId, String code) {
        User user = findUserForUpdate(userId);
        if (user.isTotpEnabled()) {
            throw new ConflictException("Google Authenticator is already enabled.");
        }
        if (user.getTotpPendingSecretCiphertext() == null || user.getTotpPendingSecretIv() == null) {
            throw new BadRequestException("No pending Google Authenticator setup found. Start setup first.");
        }

        enforceNotLocked(user);
        String pendingSecret = totpEncryptionService.decrypt(
                user.getTotpPendingSecretCiphertext(),
                user.getTotpPendingSecretIv()
        );
        Optional<Long> matchedStep = totpService.verifyCode(pendingSecret, code, null);
        if (matchedStep.isEmpty()) {
            recordTotpFailure(user);
            throw new BadRequestException("Invalid or expired 6-digit authenticator code.");
        }

        user.setTotpSecretCiphertext(user.getTotpPendingSecretCiphertext());
        user.setTotpSecretIv(user.getTotpPendingSecretIv());
        user.setTotpPendingSecretCiphertext(null);
        user.setTotpPendingSecretIv(null);
        user.setTotpEnabled(true);
        user.setTotpLastAcceptedStep(matchedStep.get());
        user.setTotpFailedAttempts(0);
        user.setTotpLockedUntil(null);
        userRepository.saveAndFlush(user);

        List<String> recoveryCodes = recoveryCodeService.generateAndReplaceForUser(user);
        return new TotpActivationResponse(
                true,
                recoveryCodes,
                "Google Authenticator enabled. Save these one-time recovery codes securely—they will only be shown once."
        );
    }

    @Transactional(noRollbackFor = {BadRequestException.class, TooManyRequestsException.class})
    public TotpSetupResponse beginReplacement(UUID userId, TotpActionAuthRequest request) {
        totpEncryptionService.validateConfigured();
        User user = findUserForUpdate(userId);
        if (!user.isTotpEnabled()) {
            throw new BadRequestException("Google Authenticator is not currently enabled.");
        }

        verifyCurrentPasswordAndTotpOrRecovery(user, request.currentPassword(), request.code(), true);

        // Keep existing secret active until the new secret is verified in confirmReplacement.
        String newRawSecret = totpService.generateSecret();
        TotpEncryptionService.EncryptedSecret encrypted = totpEncryptionService.encrypt(newRawSecret);
        user.setTotpPendingSecretCiphertext(encrypted.ciphertextBase64());
        user.setTotpPendingSecretIv(encrypted.ivBase64());
        userRepository.saveAndFlush(user);

        String qrDataUri = totpService.generateQrDataUri(user.getEmail(), newRawSecret);
        return new TotpSetupResponse(
                qrDataUri,
                newRawSecret,
                totpService.getIssuer(),
                "Scan the new QR code and verify a code from your new authenticator to complete replacement."
        );
    }

    @Transactional(noRollbackFor = {BadRequestException.class, TooManyRequestsException.class})
    public TotpActivationResponse confirmReplacement(UUID userId, String newCode) {
        User user = findUserForUpdate(userId);
        if (!user.isTotpEnabled()) {
            throw new BadRequestException("Google Authenticator is not currently enabled.");
        }
        if (user.getTotpPendingSecretCiphertext() == null || user.getTotpPendingSecretIv() == null) {
            throw new BadRequestException("No pending authenticator replacement found. Start replacement first.");
        }

        enforceNotLocked(user);
        String pendingSecret = totpEncryptionService.decrypt(
                user.getTotpPendingSecretCiphertext(),
                user.getTotpPendingSecretIv()
        );
        Optional<Long> matchedStep = totpService.verifyCode(pendingSecret, newCode, null);
        if (matchedStep.isEmpty()) {
            recordTotpFailure(user);
            throw new BadRequestException("Invalid or expired 6-digit code for the new authenticator.");
        }

        user.setTotpSecretCiphertext(user.getTotpPendingSecretCiphertext());
        user.setTotpSecretIv(user.getTotpPendingSecretIv());
        user.setTotpPendingSecretCiphertext(null);
        user.setTotpPendingSecretIv(null);
        user.setTotpLastAcceptedStep(matchedStep.get());
        user.setTotpFailedAttempts(0);
        user.setTotpLockedUntil(null);
        userRepository.saveAndFlush(user);

        List<String> recoveryCodes = recoveryCodeService.generateAndReplaceForUser(user);
        return new TotpActivationResponse(
                true,
                recoveryCodes,
                "Google Authenticator replaced. Save your new one-time recovery codes securely."
        );
    }

    @Transactional(noRollbackFor = {BadRequestException.class, TooManyRequestsException.class})
    public void disable(UUID userId, TotpActionAuthRequest request) {
        User user = findUserForUpdate(userId);
        if (!user.isTotpEnabled()) {
            throw new BadRequestException("Google Authenticator is already disabled.");
        }

        verifyCurrentPasswordAndTotpOrRecovery(user, request.currentPassword(), request.code(), true);

        user.setTotpEnabled(false);
        user.setTotpSecretCiphertext(null);
        user.setTotpSecretIv(null);
        user.setTotpPendingSecretCiphertext(null);
        user.setTotpPendingSecretIv(null);
        user.setTotpLastAcceptedStep(null);
        user.setTotpFailedAttempts(0);
        user.setTotpLockedUntil(null);
        userRepository.saveAndFlush(user);

        recoveryCodeService.invalidateAllForUser(userId);
    }

    @Transactional(noRollbackFor = {BadRequestException.class, TooManyRequestsException.class})
    public RecoveryCodesResponse regenerateRecoveryCodes(UUID userId, TotpActionAuthRequest request) {
        User user = findUserForUpdate(userId);
        if (!user.isTotpEnabled()) {
            throw new BadRequestException("Enable Google Authenticator before generating recovery codes.");
        }

        // Require an active 6-digit TOTP code (not a recovery code) to regenerate backup codes.
        verifyCurrentPasswordAndTotpOrRecovery(user, request.currentPassword(), request.code(), false);

        List<String> codes = recoveryCodeService.generateAndReplaceForUser(user);
        return new RecoveryCodesResponse(
                codes,
                "New recovery codes generated. All previous recovery codes are now invalid."
        );
    }

    /**
     * Verifies a 6-digit TOTP code (or optionally a single-use recovery code) for forgot-password
     * and dashboard authenticator actions, enforcing lockout and replay protection.
     */
    public boolean verifyForUser(User user, String rawCode, boolean allowRecoveryCode) {
        enforceNotLocked(user);
        String activeSecret = totpEncryptionService.decrypt(
                user.getTotpSecretCiphertext(),
                user.getTotpSecretIv()
        );

        Optional<Long> matchedStep = totpService.verifyCode(activeSecret, rawCode, user.getTotpLastAcceptedStep());
        if (matchedStep.isPresent()) {
            user.setTotpLastAcceptedStep(matchedStep.get());
            user.setTotpFailedAttempts(0);
            user.setTotpLockedUntil(null);
            userRepository.saveAndFlush(user);
            return true;
        }

        if (allowRecoveryCode && recoveryCodeService.verifyAndConsume(user, rawCode)) {
            user.setTotpFailedAttempts(0);
            user.setTotpLockedUntil(null);
            userRepository.saveAndFlush(user);
            return true;
        }

        recordTotpFailure(user);
        return false;
    }

    private void verifyCurrentPasswordAndTotpOrRecovery(
            User user,
            String currentPassword,
            String code,
            boolean allowRecoveryCode
    ) {
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new BadRequestException("Current password is incorrect.");
        }

        if (!verifyForUser(user, code, allowRecoveryCode)) {
            throw new BadRequestException("Invalid authenticator" + (allowRecoveryCode ? " or recovery" : "") + " code.");
        }
    }

    private void enforceNotLocked(User user) {
        Instant lockedUntil = user.getTotpLockedUntil();
        if (lockedUntil != null && Instant.now().isBefore(lockedUntil)) {
            throw new TooManyRequestsException(
                    "Too many failed authenticator attempts. Please wait before trying again."
            );
        }
    }

    private void recordTotpFailure(User user) {
        int nextAttempts = user.getTotpFailedAttempts() + 1;
        if (nextAttempts >= maxVerifyAttempts) {
            user.setTotpFailedAttempts(0);
            user.setTotpLockedUntil(Instant.now().plusSeconds(LOCKOUT_SECONDS));
        } else {
            user.setTotpFailedAttempts(nextAttempts);
        }
        userRepository.saveAndFlush(user);
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user account was not found"));
    }

    private User findUserForUpdate(UUID userId) {
        return userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user account was not found"));
    }
}
