package com.codeatlas.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * Registered CODEATLAS AI user account persisted in MySQL.
 */
@Entity
@Table(
        name = "users",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_users_email", columnNames = "email")
        }
)
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private UUID id;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "email", nullable = false, length = 255)
    private String email;

    @Column(name = "password", nullable = false, length = 255)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 30)
    private Role role = Role.USER;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified = true;

    @Column(name = "totp_enabled", nullable = false)
    private boolean totpEnabled = false;

    @Column(name = "totp_secret_ciphertext", length = 512)
    private String totpSecretCiphertext;

    @Column(name = "totp_secret_iv", length = 64)
    private String totpSecretIv;

    @Column(name = "totp_pending_secret_ciphertext", length = 512)
    private String totpPendingSecretCiphertext;

    @Column(name = "totp_pending_secret_iv", length = 64)
    private String totpPendingSecretIv;

    @Column(name = "totp_last_accepted_step")
    private Long totpLastAcceptedStep;

    @Column(name = "totp_failed_attempts", nullable = false)
    private int totpFailedAttempts = 0;

    @Column(name = "totp_locked_until")
    private Instant totpLockedUntil;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        this.email = normalizeEmail(this.email);
        if (this.role == null) {
            this.role = Role.USER;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
        this.email = normalizeEmail(this.email);
    }

    public static String normalizeEmail(String rawEmail) {
        return rawEmail == null ? null : rawEmail.trim().toLowerCase(Locale.ROOT);
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name == null ? null : name.trim();
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = normalizeEmail(email);
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public void setEmailVerified(boolean emailVerified) {
        this.emailVerified = emailVerified;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public boolean isTotpEnabled() {
        return totpEnabled;
    }

    public void setTotpEnabled(boolean totpEnabled) {
        this.totpEnabled = totpEnabled;
    }

    public String getTotpSecretCiphertext() {
        return totpSecretCiphertext;
    }

    public void setTotpSecretCiphertext(String totpSecretCiphertext) {
        this.totpSecretCiphertext = totpSecretCiphertext;
    }

    public String getTotpSecretIv() {
        return totpSecretIv;
    }

    public void setTotpSecretIv(String totpSecretIv) {
        this.totpSecretIv = totpSecretIv;
    }

    public String getTotpPendingSecretCiphertext() {
        return totpPendingSecretCiphertext;
    }

    public void setTotpPendingSecretCiphertext(String totpPendingSecretCiphertext) {
        this.totpPendingSecretCiphertext = totpPendingSecretCiphertext;
    }

    public String getTotpPendingSecretIv() {
        return totpPendingSecretIv;
    }

    public void setTotpPendingSecretIv(String totpPendingSecretIv) {
        this.totpPendingSecretIv = totpPendingSecretIv;
    }

    public Long getTotpLastAcceptedStep() {
        return totpLastAcceptedStep;
    }

    public void setTotpLastAcceptedStep(Long totpLastAcceptedStep) {
        this.totpLastAcceptedStep = totpLastAcceptedStep;
    }

    public int getTotpFailedAttempts() {
        return totpFailedAttempts;
    }

    public void setTotpFailedAttempts(int totpFailedAttempts) {
        this.totpFailedAttempts = totpFailedAttempts;
    }

    public Instant getTotpLockedUntil() {
        return totpLockedUntil;
    }

    public void setTotpLockedUntil(Instant totpLockedUntil) {
        this.totpLockedUntil = totpLockedUntil;
    }
}
