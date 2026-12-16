package com.codeatlas.service;

import com.codeatlas.exception.CredentialConfigurationException;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.HashingAlgorithm;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TotpServiceAndEncryptionTest {

    private static final String TEST_KEY = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes());

    @Test
    void encryptsAndDecryptsTotpSecretsWithRandomIvAndRejectsInvalidKeys() {
        TotpEncryptionService encryptionService = new TotpEncryptionService(TEST_KEY);
        String rawSecret = "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP";

        TotpEncryptionService.EncryptedSecret first = encryptionService.encrypt(rawSecret);
        TotpEncryptionService.EncryptedSecret second = encryptionService.encrypt(rawSecret);

        assertThat(first.ciphertextBase64()).isNotEqualTo(rawSecret);
        assertThat(first.ivBase64()).isNotEqualTo(second.ivBase64());
        assertThat(first.ciphertextBase64()).isNotEqualTo(second.ciphertextBase64());
        assertThat(encryptionService.decrypt(first.ciphertextBase64(), first.ivBase64())).isEqualTo(rawSecret);

        TotpEncryptionService missingKeyService = new TotpEncryptionService("");
        assertThatThrownBy(() -> missingKeyService.encrypt(rawSecret))
                .isInstanceOf(CredentialConfigurationException.class);

        TotpEncryptionService shortKeyService = new TotpEncryptionService(
                Base64.getEncoder().encodeToString("too-short".getBytes())
        );
        assertThatThrownBy(shortKeyService::validateConfigured)
                .isInstanceOf(CredentialConfigurationException.class);
    }

    @Test
    void generatesQrDataUriAndEnforcesWindowSkewAndReplayProtection() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-16T06:00:00Z"));
        TotpService totpService = new TotpService("CODEATLAS AI", 30, 6, 1, clock);
        DefaultCodeGenerator generator = new DefaultCodeGenerator(HashingAlgorithm.SHA1, 6);

        String secret = totpService.generateSecret();
        assertThat(secret).hasSize(32);

        String qrDataUri = totpService.generateQrDataUri("ada@gmail.com", secret);
        assertThat(qrDataUri).startsWith("data:image/png;base64,");

        long currentStep = Math.floorDiv(clock.instant().getEpochSecond(), 30L);
        String validNow = generator.generate(secret, currentStep);
        String validSkewPast = generator.generate(secret, currentStep - 1);
        String expiredTwoStepsAgo = generator.generate(secret, currentStep - 2);
        String futureTwoSteps = generator.generate(secret, currentStep + 2);

        // Invalid & out-of-window codes are rejected
        assertThat(totpService.verifyCode(secret, "abcdef", null)).isEmpty();
        assertThat(totpService.verifyCode(secret, expiredTwoStepsAgo, null)).isEmpty();
        assertThat(totpService.verifyCode(secret, futureTwoSteps, null)).isEmpty();

        // Skewed code (-1 step) succeeds initially
        Optional<Long> skewedMatch = totpService.verifyCode(secret, validSkewPast, null);
        assertThat(skewedMatch).contains(currentStep - 1);

        // Replay of the exact same time step is rejected
        assertThat(totpService.verifyCode(secret, validSkewPast, skewedMatch.get())).isEmpty();

        // Current step (> lastAcceptedStep) succeeds
        Optional<Long> currentMatch = totpService.verifyCode(secret, validNow, skewedMatch.get());
        assertThat(currentMatch).contains(currentStep);

        // Replay of current step is rejected
        assertThat(totpService.verifyCode(secret, validNow, currentMatch.get())).isEmpty();
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
