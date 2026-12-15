CREATE TABLE ai_conversations (
    id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    configuration_id VARCHAR(36) NULL,
    provider_id VARCHAR(40) NOT NULL,
    model_id VARCHAR(150) NOT NULL,
    title VARCHAR(200) NOT NULL,
    message_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    last_message_at TIMESTAMP(6) NULL,
    CONSTRAINT pk_ai_conversations PRIMARY KEY (id),
    CONSTRAINT fk_ai_conv_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_ai_conv_config FOREIGN KEY (configuration_id) REFERENCES ai_provider_configurations (id) ON DELETE SET NULL
);

CREATE INDEX idx_ai_conv_user_updated ON ai_conversations (user_id, updated_at);

CREATE TABLE ai_messages (
    id VARCHAR(36) NOT NULL,
    conversation_id VARCHAR(36) NOT NULL,
    role VARCHAR(20) NOT NULL,
    content LONGTEXT NOT NULL,
    provider_id VARCHAR(40) NULL,
    model_id VARCHAR(150) NULL,
    status VARCHAR(30) NOT NULL,
    error_message VARCHAR(500) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_ai_messages PRIMARY KEY (id),
    CONSTRAINT fk_ai_msg_conv FOREIGN KEY (conversation_id) REFERENCES ai_conversations (id) ON DELETE CASCADE
);

CREATE INDEX idx_ai_msg_conv_created ON ai_messages (conversation_id, created_at);
