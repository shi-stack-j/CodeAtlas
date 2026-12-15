package com.codeatlas.service;

import com.codeatlas.exception.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EmailValidationServiceTest {

    private EmailValidationService service;

    @BeforeEach
    void setUp() {
        service = new EmailValidationService(
                new ClassPathResource("disposable-email-domains.txt"),
                "customburner.example"
        );
        service.loadBlocklist();
    }

    @Test
    void normalizesAndAcceptsLegitimateProviders() {
        assertThat(service.normalizeAndValidateForRegistration("  Dev.User+tag@Gmail.COM "))
                .isEqualTo("dev.user+tag@gmail.com");
        assertThat(service.normalizeAndValidateForRegistration("alice@outlook.com"))
                .isEqualTo("alice@outlook.com");
        assertThat(service.normalizeAndValidateForRegistration("bob@yahoo.com"))
                .isEqualTo("bob@yahoo.com");
        assertThat(service.normalizeAndValidateForRegistration("engineer@company.io"))
                .isEqualTo("engineer@company.io");
    }

    @Test
    void rejectsKnownDisposableDomainsAndSubdomains() {
        assertThatThrownBy(() -> service.normalizeAndValidateForRegistration("fake@mailinator.com"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Disposable or temporary email");

        assertThatThrownBy(() -> service.normalizeAndValidateForRegistration("USER@Sub.YOPMAIL.COM"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Disposable or temporary email");

        assertThatThrownBy(() -> service.normalizeAndValidateForRegistration("temp@10minutemail.com"))
                .isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> service.normalizeAndValidateForRegistration("extra@customburner.example"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsMalformedEmailsAndInvalidDomains() {
        assertThatThrownBy(() -> service.normalizeAndValidateForRegistration("not-an-email"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.normalizeAndValidateForRegistration("user@localhost"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.normalizeAndValidateForRegistration("user@bad..domain.com"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.normalizeAndValidateForRegistration("user@domain.invalid"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.normalizeAndValidateForRegistration("user@.com"))
                .isInstanceOf(BadRequestException.class);
    }
}
