package com.codeatlas.service;

import com.codeatlas.entity.EmailOtpDailyQuota;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Isolated transaction helper that ensures a quota row exists for (email, utcDate)
 * without polluting the caller persistence context or failing on concurrent inserts.
 */
@Component
public class OtpQuotaRowInitializer {

    private final TransactionTemplate requiresNewTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    public OtpQuotaRowInitializer(PlatformTransactionManager transactionManager) {
        this.requiresNewTemplate = new TransactionTemplate(transactionManager);
        this.requiresNewTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void ensureRowExists(String normalizedEmail, LocalDate utcDate) {
        requiresNewTemplate.executeWithoutResult(status -> {
            EmailOtpDailyQuota quota = new EmailOtpDailyQuota();
            quota.setEmail(normalizedEmail);
            quota.setUtcDate(utcDate);
            quota.setSentCount(0);
            quota.setLastSentAt(Instant.now());
            try {
                entityManager.persist(quota);
                entityManager.flush();
            } catch (PersistenceException | DataIntegrityViolationException ignoredConcurrentInsert) {
                // Concurrent request created the row first; roll back cleanly without propagating.
                status.setRollbackOnly();
            }
        });
    }
}
