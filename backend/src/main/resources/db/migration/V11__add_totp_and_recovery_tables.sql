ALTER TABLE users ADD COLUMN totp_enabled BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE users ADD COLUMN totp_secret_ciphertext VARCHAR(512) NULL;
ALTER TABLE users ADD COLUMN totp_secret_iv VARCHAR(64) NULL;
ALTER TABLE users ADD COLUMN totp_pending_secret_ciphertext VARCHAR(512) NULL;
ALTER TABLE users ADD COLUMN totp_pending_secret_iv VARCHAR(64) NULL;
ALTER TABLE users ADD COLUMN totp_last_accepted_step BIGINT NULL;
ALTER TABLE users ADD COLUMN totp_failed_attempts INT NOT NULL DEFAULT 0;
ALTER TABLE users ADD COLUMN totp_locked_until TIMESTAMP(6) NULL;

CREATE TABLE pending_totp_registrations (
    id VARCHAR(36) NOT NULL,
    email VARCHAR(255) NOT NULL,
    pending_name VARCHAR(100) NOT NULL,
    pending_password_hash VARCHAR(255) NOT NULL,
    secret_ciphertext VARCHAR(512) NOT NULL,
    secret_iv VARCHAR(64) NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    attempt_count INT NOT NULL DEFAULT 0,
    max_attempts INT NOT NULL DEFAULT 5,
    consumed BOOLEAN NOT NULL DEFAULT FALSE,
    invalidated BOOLEAN NOT NULL DEFAULT FALSE,
    client_ip VARCHAR(64) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_pending_totp_registrations PRIMARY KEY (id)
);

CREATE INDEX idx_pending_totp_reg_lookup
    ON pending_totp_registrations (email, consumed, invalidated);

CREATE INDEX idx_pending_totp_reg_expires
    ON pending_totp_registrations (expires_at);

CREATE TABLE user_recovery_codes (
    id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    code_hash VARCHAR(64) NOT NULL,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    used_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_user_recovery_codes PRIMARY KEY (id),
    CONSTRAINT fk_user_recovery_codes_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_recovery_codes_user_used
    ON user_recovery_codes (user_id, used);
