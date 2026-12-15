package com.codeatlas.ai;

import com.codeatlas.exception.BadRequestException;
import com.codeatlas.exception.CredentialConfigurationException;
import com.codeatlas.service.AiCredentialEncryptionService;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiSecurityAndEncryptionTest {

    private static final String TEST_KEY = Base64.getEncoder().encodeToString(
            "0123456789abcdef0123456789abcdef".getBytes()
    );

    @Test
    void encryptsWithUniqueIvPerOperationAndDecryptsCorrectly() {
        AiCredentialEncryptionService service = new AiCredentialEncryptionService(TEST_KEY);

        var first = service.encrypt("sk-live-secret-key-9876");
        var second = service.encrypt("sk-live-secret-key-9876");

        assertThat(first.ciphertextBase64()).isNotEqualTo("sk-live-secret-key-9876");
        assertThat(first.ivBase64()).isNotEqualTo(second.ivBase64());
        assertThat(first.ciphertextBase64()).isNotEqualTo(second.ciphertextBase64());
        assertThat(first.maskedKey()).isEqualTo("••••••••••••9876");

        assertThat(service.decrypt(first.ciphertextBase64(), first.ivBase64()))
                .isEqualTo("sk-live-secret-key-9876");
        assertThat(service.decrypt(second.ciphertextBase64(), second.ivBase64()))
                .isEqualTo("sk-live-secret-key-9876");
    }

    @Test
    void failsSafelyWhenEncryptionKeyIsMissingOrInvalid() {
        AiCredentialEncryptionService missing = new AiCredentialEncryptionService("");
        assertThatThrownBy(() -> missing.encrypt("sk-secret-1234"))
                .isInstanceOf(CredentialConfigurationException.class);

        AiCredentialEncryptionService shortKey = new AiCredentialEncryptionService(
                Base64.getEncoder().encodeToString("too-short".getBytes())
        );
        assertThatThrownBy(() -> shortKey.encrypt("sk-secret-1234"))
                .isInstanceOf(CredentialConfigurationException.class);
    }

    @Test
    void customEndpointValidatorEnforcesHttpsAndBlocksSsrfTargets() {
        CustomEndpointValidator validator = new CustomEndpointValidator(host -> switch (host) {
            case "api.public-llm.example" -> new InetAddress[]{InetAddress.getByAddress(new byte[]{93, (byte) 184, (byte) 216, 34})};
            case "internal.corp" -> new InetAddress[]{InetAddress.getByAddress(new byte[]{10, 0, 0, 15})};
            case "home.router" -> new InetAddress[]{InetAddress.getByAddress(new byte[]{(byte) 192, (byte) 168, 1, 1})};
            case "aws.meta" -> new InetAddress[]{InetAddress.getByAddress(new byte[]{(byte) 169, (byte) 254, (byte) 169, (byte) 254})};
            default -> new InetAddress[]{InetAddress.getByAddress(new byte[]{127, 0, 0, 1})};
        });

        assertThat(validator.validateAndNormalize("https://api.public-llm.example/v1/"))
                .isEqualTo("https://api.public-llm.example/v1");

        assertThatThrownBy(() -> validator.validateAndNormalize("http://api.public-llm.example/v1"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> validator.validateAndNormalize("https://localhost:8080/v1"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> validator.validateAndNormalize("https://metadata.google.internal/computeMetadata/v1"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> validator.validateAndNormalize("https://internal.corp/v1"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> validator.validateAndNormalize("https://home.router/v1"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> validator.validateAndNormalize("https://aws.meta/latest"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> validator.validateAndNormalize("https://user:pass@api.public-llm.example/v1"))
                .isInstanceOf(BadRequestException.class);
    }
}
