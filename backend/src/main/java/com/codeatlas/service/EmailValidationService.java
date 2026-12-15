package com.codeatlas.service;

import com.codeatlas.entity.User;
import com.codeatlas.exception.BadRequestException;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validates and normalizes email addresses and enforces server-side disposable domain rejection.
 * MX record existence is never treated as proof of real mailbox ownership.
 */
@Service
public class EmailValidationService {

    private static final Logger log = LoggerFactory.getLogger(EmailValidationService.class);

    private static final int MAX_EMAIL_LENGTH = 254;
    private static final int MAX_LOCAL_LENGTH = 64;
    private static final Pattern LOCAL_PART_PATTERN =
            Pattern.compile("^[a-z0-9](?:[a-z0-9._+-]{0,62}[a-z0-9])?$");
    private static final Pattern DOMAIN_LABEL_PATTERN =
            Pattern.compile("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$");
    private static final Pattern TLD_PATTERN =
            Pattern.compile("^[a-z]{2,24}$");
    private static final Set<String> RESERVED_INVALID_TLDS =
            Set.of("invalid", "local", "localhost", "onion", "arpa");

    private final Resource blocklistResource;
    private final String extraDisposableDomains;
    private Set<String> blockedDomains = Set.of();

    public EmailValidationService(
            @Value("classpath:disposable-email-domains.txt") Resource blocklistResource,
            @Value("${app.otp.extra-disposable-domains:}") String extraDisposableDomains
    ) {
        this.blocklistResource = blocklistResource;
        this.extraDisposableDomains = extraDisposableDomains;
    }

    @PostConstruct
    void loadBlocklist() {
        Set<String> loaded = new HashSet<>();
        if (blocklistResource != null && blocklistResource.exists()) {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(blocklistResource.getInputStream(), StandardCharsets.UTF_8)
            )) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String normalized = normalizeDomainToken(line);
                    if (!normalized.isEmpty() && !normalized.startsWith("#")) {
                        loaded.add(normalized);
                    }
                }
            } catch (IOException ex) {
                log.error("Failed to load disposable email blocklist", ex);
                throw new IllegalStateException("Unable to load disposable email blocklist", ex);
            }
        }

        if (extraDisposableDomains != null && !extraDisposableDomains.isBlank()) {
            for (String token : extraDisposableDomains.split(",")) {
                String normalized = normalizeDomainToken(token);
                if (!normalized.isEmpty()) {
                    loaded.add(normalized);
                }
            }
        }

        this.blockedDomains = Collections.unmodifiableSet(loaded);
        log.info("Loaded {} disposable email domains into server-side blocklist", this.blockedDomains.size());
    }

    /**
     * Normalizes an email address, validates syntax and domain structure,
     * and rejects disposable/temporary email providers.
     */
    public String normalizeAndValidateForRegistration(String rawEmail) {
        String normalized = normalizeAndValidateSyntax(rawEmail);
        String domain = extractDomain(normalized);
        if (isDisposableDomain(domain)) {
            throw new BadRequestException(
                    "Disposable or temporary email addresses are not allowed. Please use a permanent personal or work email."
            );
        }
        return normalized;
    }

    /**
     * Normalizes an email address and enforces valid syntax and domain format.
     */
    public String normalizeAndValidateSyntax(String rawEmail) {
        String normalized = User.normalizeEmail(rawEmail);
        if (normalized == null || normalized.isEmpty() || normalized.length() > MAX_EMAIL_LENGTH) {
            throw new BadRequestException("Enter a valid email address");
        }

        int atIdx = normalized.indexOf('@');
        if (atIdx <= 0 || atIdx != normalized.lastIndexOf('@') || atIdx == normalized.length() - 1) {
            throw new BadRequestException("Enter a valid email address");
        }

        String local = normalized.substring(0, atIdx);
        String domain = normalized.substring(atIdx + 1);

        if (local.length() > MAX_LOCAL_LENGTH
                || local.contains("..")
                || !LOCAL_PART_PATTERN.matcher(local).matches()) {
            throw new BadRequestException("Enter a valid email address");
        }

        if (!isValidDomainSyntax(domain)) {
            throw new BadRequestException("Enter a valid email domain");
        }

        return normalized;
    }

    public boolean isDisposableDomain(String domain) {
        if (domain == null || domain.isBlank()) {
            return true;
        }
        String candidate = domain.trim().toLowerCase(Locale.ROOT);
        while (candidate.contains(".")) {
            if (blockedDomains.contains(candidate)) {
                return true;
            }
            int nextDot = candidate.indexOf('.');
            if (nextDot < 0 || nextDot == candidate.length() - 1) {
                break;
            }
            candidate = candidate.substring(nextDot + 1);
        }
        return false;
    }

    public int getBlockedDomainCount() {
        return blockedDomains.size();
    }

    private boolean isValidDomainSyntax(String domain) {
        if (domain == null || domain.length() > 253 || domain.startsWith(".") || domain.endsWith(".") || domain.contains("..")) {
            return false;
        }
        String[] labels = domain.split("\\.");
        if (labels.length < 2) {
            return false;
        }
        for (String label : labels) {
            if (label.isEmpty() || !DOMAIN_LABEL_PATTERN.matcher(label).matches()) {
                return false;
            }
        }
        String tld = labels[labels.length - 1];
        if (!TLD_PATTERN.matcher(tld).matches()) {
            return false;
        }
        return !RESERVED_INVALID_TLDS.contains(tld);
    }

    private static String extractDomain(String normalizedEmail) {
        int idx = normalizedEmail.lastIndexOf('@');
        return normalizedEmail.substring(idx + 1);
    }

    private static String normalizeDomainToken(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim().toLowerCase(Locale.ROOT);
        if (trimmed.startsWith("#")) {
            return trimmed;
        }
        return trimmed.startsWith("@") ? trimmed.substring(1) : trimmed;
    }
}
