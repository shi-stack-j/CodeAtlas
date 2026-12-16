package com.codeatlas.service;

import dev.samstevens.totp.code.CodeGenerator;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.HashingAlgorithm;
import dev.samstevens.totp.exceptions.CodeGenerationException;
import dev.samstevens.totp.exceptions.QrGenerationException;
import dev.samstevens.totp.qr.QrData;
import dev.samstevens.totp.qr.QrGenerator;
import dev.samstevens.totp.qr.ZxingPngQrGenerator;
import dev.samstevens.totp.secret.DefaultSecretGenerator;
import dev.samstevens.totp.secret.SecretGenerator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Generates RFC 6238 TOTP secrets, provisioning QR codes, and verifies 6-digit codes
 * with configurable clock-skew tolerance and replay protection per time step.
 */
@Service
public class TotpService {

    private static final Pattern SIX_DIGIT_CODE_PATTERN = Pattern.compile("^\\d{6}$");

    private final SecretGenerator secretGenerator;
    private final CodeGenerator codeGenerator;
    private final QrGenerator qrGenerator;
    private final String issuer;
    private final int periodSeconds;
    private final int digits;
    private final int allowedDiscrepancy;
    private final Clock clock;

    @Autowired
    public TotpService(
            @Value("${app.totp.issuer:CODEATLAS AI}") String issuer,
            @Value("${app.totp.period-seconds:30}") int periodSeconds,
            @Value("${app.totp.digits:6}") int digits,
            @Value("${app.totp.allowed-discrepancy:1}") int allowedDiscrepancy
    ) {
        this(issuer, periodSeconds, digits, allowedDiscrepancy, Clock.systemUTC());
    }

    TotpService(
            String issuer,
            int periodSeconds,
            int digits,
            int allowedDiscrepancy,
            Clock clock
    ) {
        this.issuer = (issuer == null || issuer.isBlank()) ? "CODEATLAS AI" : issuer.trim();
        this.periodSeconds = Math.max(15, periodSeconds);
        this.digits = Math.max(6, digits);
        this.allowedDiscrepancy = Math.max(0, Math.min(2, allowedDiscrepancy));
        this.clock = clock;
        this.secretGenerator = new DefaultSecretGenerator(32);
        this.codeGenerator = new DefaultCodeGenerator(HashingAlgorithm.SHA1, this.digits);
        this.qrGenerator = new ZxingPngQrGenerator();
    }

    public String generateSecret() {
        return secretGenerator.generate();
    }

    public String generateQrDataUri(String accountEmail, String base32Secret) {
        QrData qrData = new QrData.Builder()
                .label(accountEmail)
                .secret(base32Secret)
                .issuer(issuer)
                .algorithm(HashingAlgorithm.SHA1)
                .digits(digits)
                .period(periodSeconds)
                .build();
        try {
            byte[] pngBytes = qrGenerator.generate(qrData);
            return "data:" + qrGenerator.getImageMimeType() + ";base64,"
                    + Base64.getEncoder().encodeToString(pngBytes);
        } catch (QrGenerationException ex) {
            throw new IllegalStateException("Unable to generate authenticator QR code", ex);
        }
    }

    /**
     * Verifies a 6-digit TOTP code against the given secret and returns the matched time step
     * only if it has not already been accepted (replay protection).
     */
    public Optional<Long> verifyCode(String base32Secret, String rawCode, Long lastAcceptedStep) {
        if (base32Secret == null || base32Secret.isBlank() || rawCode == null) {
            return Optional.empty();
        }
        String normalizedCode = rawCode.trim();
        if (!SIX_DIGIT_CODE_PATTERN.matcher(normalizedCode).matches()) {
            return Optional.empty();
        }

        long currentStep = Math.floorDiv(Instant.now(clock).getEpochSecond(), periodSeconds);
        byte[] candidateBytes = normalizedCode.getBytes(StandardCharsets.UTF_8);

        for (int offset = -allowedDiscrepancy; offset <= allowedDiscrepancy; offset++) {
            long candidateStep = currentStep + offset;
            if (candidateStep < 0) {
                continue;
            }
            try {
                String expected = codeGenerator.generate(base32Secret, candidateStep);
                if (MessageDigest.isEqual(candidateBytes, expected.getBytes(StandardCharsets.UTF_8))) {
                    if (lastAcceptedStep != null && candidateStep <= lastAcceptedStep) {
                        return Optional.empty();
                    }
                    return Optional.of(candidateStep);
                }
            } catch (CodeGenerationException ex) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    public String getIssuer() {
        return issuer;
    }
}
