CREATE TABLE repository_documents (
    id VARCHAR(36) NOT NULL,
    repository_id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    category VARCHAR(50) NOT NULL,
    title VARCHAR(200) NOT NULL,
    content LONGTEXT NOT NULL,
    provider_id VARCHAR(40) NOT NULL,
    model_id VARCHAR(150) NOT NULL,
    analysis_run_id VARCHAR(36) NULL,
    citations_json LONGTEXT NULL,
    version INT NOT NULL DEFAULT 1,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_repository_documents PRIMARY KEY (id),
    CONSTRAINT fk_repo_docs_repository FOREIGN KEY (repository_id) REFERENCES repositories (id) ON DELETE CASCADE,
    CONSTRAINT fk_repo_docs_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uk_repo_docs_repo_user_cat UNIQUE (repository_id, user_id, category)
);

CREATE INDEX idx_repo_docs_repo_user ON repository_documents (repository_id, user_id);
