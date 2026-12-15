package com.codeatlas.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Tracks daily UTC OTP send count per normalized email address across all auth flows.
 */
@Entity
@Table(
        name = "email_otp_daily_quotas",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_otp_daily_quota_email_date", columnNames = {"email", "quota_date"})
        }
)
public class EmailOtpDailyQuota {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private UUID id;

    @Column(name = "email", nullable = false, length = 255)
    private String email;

    @Column(name = "quota_date", nullable = false)
    private LocalDate utcDate;

    @Column(name = "sent_count", nullable = false)
    private int sentCount = 0;

    @Column(name = "last_sent_at", nullable = false)
    private Instant lastSentAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.lastSentAt == null) {
            this.lastSentAt = now;
        }
        this.updatedAt = now;
        this.email = User.normalizeEmail(this.email);
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
        this.email = User.normalizeEmail(this.email);
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = User.normalizeEmail(email);
    }

    public LocalDate getUtcDate() {
        return utcDate;
    }

    public void setUtcDate(LocalDate utcDate) {
        this.utcDate = utcDate;
    }

    public int getSentCount() {
        return sentCount;
    }

    public void setSentCount(int sentCount) {
        this.sentCount = sentCount;
    }

    public Instant getLastSentAt() {
        return lastSentAt;
    }

    public void setLastSentAt(Instant lastSentAt) {
        this.lastSentAt = lastSentAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
