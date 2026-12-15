ALTER TABLE ai_conversations
    ADD COLUMN repository_id VARCHAR(36) NULL;

ALTER TABLE ai_conversations
    ADD CONSTRAINT fk_ai_conv_repository
        FOREIGN KEY (repository_id) REFERENCES repositories (id) ON DELETE SET NULL;

CREATE INDEX idx_ai_conv_repo ON ai_conversations (repository_id);

ALTER TABLE ai_messages
    ADD COLUMN repository_id VARCHAR(36) NULL;

ALTER TABLE ai_messages
    ADD COLUMN citations_json LONGTEXT NULL;
