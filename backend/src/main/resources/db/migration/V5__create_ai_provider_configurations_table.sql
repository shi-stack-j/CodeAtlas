CREATE TABLE ai_provider_configurations (
    id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    provider_id VARCHAR(40) NOT NULL,
    selected_model_id VARCHAR(150) NOT NULL,
    credential_mode VARCHAR(30) NOT NULL,
    custom_base_url VARCHAR(500) NULL,
    encrypted_api_key TEXT NULL,
    encryption_iv VARCHAR(64) NULL,
    masked_api_key VARCHAR(64) NULL,
    connection_status VARCHAR(40) NOT NULL,
    last_test_message VARCHAR(500) NULL,
    last_tested_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_ai_provider_configurations PRIMARY KEY (id),
    CONSTRAINT fk_ai_config_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uk_ai_config_user_provider UNIQUE (user_id, provider_id)
);

CREATE INDEX idx_ai_config_user_id ON ai_provider_configurations (user_id);
