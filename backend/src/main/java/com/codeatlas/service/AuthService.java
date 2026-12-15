package com.codeatlas.service;

import com.codeatlas.dto.AuthResponse;
import com.codeatlas.dto.ForgotPasswordRequest;
import com.codeatlas.dto.LoginRequest;
import com.codeatlas.dto.OtpChallengeResponse;
import com.codeatlas.dto.PasswordResetVerificationResponse;
import com.codeatlas.dto.RegisterRequest;
import com.codeatlas.dto.ResendOtpRequest;
import com.codeatlas.dto.ResetPasswordRequest;
import com.codeatlas.dto.UserResponse;
import com.codeatlas.dto.VerifyOtpRequest;
import com.codeatlas.entity.EmailOtpChallenge;
import com.codeatlas.entity.OtpPurpose;
import com.codeatlas.entity.PasswordResetToken;
import com.codeatlas.entity.RefreshToken;
import com.codeatlas.entity.Role;
import com.codeatlas.entity.User;
import com.codeatlas.exception.BadRequestException;
import com.codeatlas.exception.ConflictException;
import com.codeatlas.exception.UnauthorizedException;
import com.codeatlas.repository.PasswordResetTokenRepository;
import com.codeatlas.repository.RefreshTokenRepository;
import com.codeatlas.repository.UserRepository;
import com.codeatlas.security.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Handles OTP-verified registration, password-based login, password recovery via OTP,
 * JWT issuance, and hashed refresh-token rotation and revocation.
 */
@Service
public class AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String GENERIC_PASSWORD_RESET_MESSAGE =
            "If an account exists for this email address, a verification code has been sent.";

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final EmailValidationService emailValidationService;
    private final EmailOtpService emailOtpService;
    private final long refreshExpirationMs;
    private final long resetTokenExpirySeconds;

    public AuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            EmailValidationService emailValidationService,
            EmailOtpService emailOtpService,
            @Value("${app.jwt.refresh-expiration-ms:604800000}") long refreshExpirationMs,
            @Value("${app.password-reset.token-expiry-seconds:600}") long resetTokenExpirySeconds
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.emailValidationService = emailValidationService;
        this.emailOtpService = emailOtpService;
        this.refreshExpirationMs = refreshExpirationMs;
        this.resetTokenExpirySeconds = Math.max(120L, resetTokenExpirySeconds);
    }

    public record TokenSession(AuthResponse authResponse, String rawRefreshToken) {
    }

    /**
     * Step 1 of registration: validate email syntax & disposable domain blocklist,
     * reject duplicate emails, and send 6-digit OTP without creating an active user yet.
     */
    public OtpChallengeResponse requestRegistrationOtp(RegisterRequest request, String clientIp) {
        String normalizedEmail = emailValidationService.normalizeAndValidateForRegistration(request.email());

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new ConflictException("An account with this email address already exists");
        }

        String passwordHash = passwordEncoder.encode(request.password());
        return emailOtpService.issueChallenge(
                normalizedEmail,
                OtpPurpose.REGISTER,
                request.name(),
                passwordHash,
                request.name(),
                clientIp
        );
    }

    /**
     * Step 2 of registration: verify OTP, create the verified User in MySQL,
     * and issue JWT access + refresh tokens.
     */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public TokenSession verifyRegistrationOtp(VerifyOtpRequest request, String clientIp) {
        String normalizedEmail = emailValidationService.normalizeAndValidateForRegistration(request.email());

        EmailOtpChallenge verified = emailOtpService.verifyAndConsume(
                request.challengeId(),
                normalizedEmail,
                OtpPurpose.REGISTER,
                request.otp(),
                clientIp
        );

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new ConflictException("An account with this email address already exists");
        }

        User user = new User();
        user.setName(verified.getPendingName());
        user.setEmail(normalizedEmail);
        user.setPassword(verified.getPendingPasswordHash());
        user.setRole(Role.USER);
        user.setEnabled(true);
        user.setEmailVerified(true);

        User saved = userRepository.save(user);
        return issueSession(saved);
    }

    /**
     * Authenticates an existing user directly with email + password and issues JWT + refresh tokens.
     */
    @Transactional
    public TokenSession login(LoginRequest request) {
        String normalizedEmail = emailValidationService.normalizeAndValidateSyntax(request.email());

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));

        if (!user.isEnabled()) {
            throw new UnauthorizedException("This account is disabled");
        }

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new UnauthorizedException("Invalid email or password");
        }

        return issueSession(user);
    }

    /**
     * Step 1 of password recovery: initiates a PASSWORD_RESET OTP challenge for enabled accounts
     * while returning a generic non-enumerating response for unregistered or disabled emails.
     */
    public OtpChallengeResponse requestPasswordResetOtp(ForgotPasswordRequest request, String clientIp) {
        String normalizedEmail = emailValidationService.normalizeAndValidateSyntax(request.email());

        User user = userRepository.findByEmail(normalizedEmail).orElse(null);
        if (user == null || !user.isEnabled()) {
            return emailOtpService.createGenericNonEnumeratingResponse(
                    normalizedEmail,
                    OtpPurpose.PASSWORD_RESET,
                    clientIp,
                    GENERIC_PASSWORD_RESET_MESSAGE
            );
        }

        return emailOtpService.issueChallenge(
                normalizedEmail,
                OtpPurpose.PASSWORD_RESET,
                null,
                null,
                user.getName(),
                clientIp
        );
    }

    /**
     * Step 2 of password recovery: verifies the OTP and issues a short-lived, single-use
     * password-reset authorization token (never a login JWT).
     */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public PasswordResetVerificationResponse verifyPasswordResetOtp(VerifyOtpRequest request, String clientIp) {
        String normalizedEmail = emailValidationService.normalizeAndValidateSyntax(request.email());

        emailOtpService.verifyAndConsume(
                request.challengeId(),
                normalizedEmail,
                OtpPurpose.PASSWORD_RESET,
                request.otp(),
                clientIp
        );

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new UnauthorizedException("Invalid or expired verification session"));

        if (!user.isEnabled()) {
            throw new UnauthorizedException("This account is disabled");
        }

        passwordResetTokenRepository.markAllUnusedAsUsedByUserId(user.getId());

        String rawResetToken = generateOpaqueToken();
        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setUser(user);
        resetToken.setTokenHash(sha256Hex(rawResetToken));
        resetToken.setExpiresAt(Instant.now().plusSeconds(resetTokenExpirySeconds));
        resetToken.setUsed(false);
        passwordResetTokenRepository.save(resetToken);

        return new PasswordResetVerificationResponse(
                rawResetToken,
                resetTokenExpirySeconds,
                "Verification code confirmed. Enter your new password."
        );
    }

    /**
     * Step 3 of password recovery: consumes the single-use reset token, updates the password
     * with BCrypt, and revokes all active refresh sessions.
     */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public void resetPassword(ResetPasswordRequest request) {
        if (!request.newPassword().equals(request.confirmNewPassword())) {
            throw new BadRequestException("New password and confirmation password do not match");
        }

        String tokenHash = sha256Hex(request.resetToken().trim());
        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> new UnauthorizedException("Invalid or expired password reset session"));

        if (resetToken.isUsed()) {
            throw new UnauthorizedException("This password reset session has already been used");
        }

        if (Instant.now().isAfter(resetToken.getExpiresAt())) {
            resetToken.setUsed(true);
            passwordResetTokenRepository.saveAndFlush(resetToken);
            throw new UnauthorizedException("Password reset session has expired. Please request a new code.");
        }

        User user = resetToken.getUser();
        if (!user.isEnabled()) {
            throw new UnauthorizedException("This account is disabled");
        }

        resetToken.setUsed(true);
        passwordResetTokenRepository.saveAndFlush(resetToken);

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.saveAndFlush(user);

        refreshTokenRepository.revokeAllActiveByUserId(user.getId());
        emailOtpService.invalidateActiveChallenges(user.getEmail(), OtpPurpose.PASSWORD_RESET);
    }

    /**
     * Resends an OTP code for an active registration or password-reset challenge,
     * respecting the 60s cooldown and shared 5/UTC-day limit.
     */
    public OtpChallengeResponse resendOtp(ResendOtpRequest request, String clientIp) {
        if (request.purpose() == OtpPurpose.REGISTER) {
            String normalizedEmail = emailValidationService.normalizeAndValidateForRegistration(request.email());
            if (userRepository.existsByEmail(normalizedEmail)) {
                throw new ConflictException("An account with this email address already exists");
            }
            return emailOtpService.resendChallenge(
                    request.challengeId(),
                    normalizedEmail,
                    OtpPurpose.REGISTER,
                    null,
                    clientIp
            );
        }

        String normalizedEmail = emailValidationService.normalizeAndValidateSyntax(request.email());
        User user = userRepository.findByEmail(normalizedEmail).orElse(null);
        if (user == null || !user.isEnabled()) {
            return emailOtpService.createGenericNonEnumeratingResponse(
                    normalizedEmail,
                    OtpPurpose.PASSWORD_RESET,
                    clientIp,
                    GENERIC_PASSWORD_RESET_MESSAGE
            );
        }

        try {
            return emailOtpService.resendChallenge(
                    request.challengeId(),
                    normalizedEmail,
                    OtpPurpose.PASSWORD_RESET,
                    user.getName(),
                    clientIp
            );
        } catch (BadRequestException missingSession) {
            // Avoid revealing whether the email has an account via missing-session errors.
            return emailOtpService.createGenericNonEnumeratingResponse(
                    normalizedEmail,
                    OtpPurpose.PASSWORD_RESET,
                    clientIp,
                    GENERIC_PASSWORD_RESET_MESSAGE
            );
        }
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public TokenSession refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new UnauthorizedException("Refresh token is missing");
        }

        String tokenHash = sha256Hex(rawRefreshToken);
        RefreshToken existingToken = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));

        User user = existingToken.getUser();

        if (existingToken.isRevoked()) {
            // Token reuse detected: revoke all active sessions for this user
            refreshTokenRepository.revokeAllActiveByUserId(user.getId());
            throw new UnauthorizedException("Refresh token has already been used or revoked");
        }

        if (existingToken.isExpired()) {
            existingToken.setRevoked(true);
            refreshTokenRepository.save(existingToken);
            throw new UnauthorizedException("Refresh token has expired");
        }

        if (!user.isEnabled()) {
            throw new UnauthorizedException("This account is disabled");
        }

        existingToken.setRevoked(true);
        refreshTokenRepository.save(existingToken);

        return issueSession(user);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String tokenHash = sha256Hex(rawRefreshToken);
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
            if (!token.isRevoked()) {
                token.setRevoked(true);
                refreshTokenRepository.save(token);
            }
        });
    }

    private TokenSession issueSession(User user) {
        String accessToken = jwtService.generateAccessToken(user);
        String rawRefreshToken = generateOpaqueToken();

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUser(user);
        refreshToken.setTokenHash(sha256Hex(rawRefreshToken));
        refreshToken.setExpiryDate(Instant.now().plusMillis(refreshExpirationMs));
        refreshToken.setRevoked(false);
        refreshTokenRepository.save(refreshToken);

        AuthResponse response = new AuthResponse(
                accessToken,
                "Bearer",
                jwtService.getAccessExpirationSeconds(),
                UserResponse.from(user)
        );
        return new TokenSession(response, rawRefreshToken);
    }

    private static String generateOpaqueToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }
}
