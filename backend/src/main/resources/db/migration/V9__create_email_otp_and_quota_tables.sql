ALTER TABLE users
    ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE email_otp_challenges (
    id VARCHAR(36) NOT NULL,
    email VARCHAR(255) NOT NULL,
    purpose VARCHAR(20) NOT NULL,
    otp_hash VARCHAR(64) NOT NULL,
    pending_name VARCHAR(100) NULL,
    pending_password_hash VARCHAR(255) NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    last_sent_at TIMESTAMP(6) NOT NULL,
    attempt_count INT NOT NULL DEFAULT 0,
    max_attempts INT NOT NULL DEFAULT 5,
    consumed BOOLEAN NOT NULL DEFAULT FALSE,
    invalidated BOOLEAN NOT NULL DEFAULT FALSE,
    client_ip VARCHAR(64) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_email_otp_challenges PRIMARY KEY (id)
);

CREATE INDEX idx_email_otp_lookup
    ON email_otp_challenges (email, purpose, consumed, invalidated);

CREATE INDEX idx_email_otp_expires_at
    ON email_otp_challenges (expires_at);

CREATE TABLE email_otp_daily_quotas (
    id VARCHAR(36) NOT NULL,
    email VARCHAR(255) NOT NULL,
    quota_date DATE NOT NULL,
    sent_count INT NOT NULL DEFAULT 0,
    last_sent_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_email_otp_daily_quotas PRIMARY KEY (id),
    CONSTRAINT uk_otp_daily_quota_email_date UNIQUE (email, quota_date)
);
