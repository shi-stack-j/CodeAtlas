CREATE TABLE repositories (
    id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    github_repo_id BIGINT NOT NULL,
    name VARCHAR(255) NOT NULL,
    full_name VARCHAR(255) NOT NULL,
    owner_username VARCHAR(255) NOT NULL,
    description TEXT,
    html_url VARCHAR(500) NOT NULL,
    default_branch VARCHAR(120) NOT NULL,
    primary_language VARCHAR(100),
    stars_count INT NOT NULL DEFAULT 0,
    forks_count INT NOT NULL DEFAULT 0,
    visibility VARCHAR(40) NOT NULL,
    last_pushed_at TIMESTAMP(6) NULL,
    status VARCHAR(40) NOT NULL,
    file_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    last_synchronized_at TIMESTAMP(6) NULL,
    CONSTRAINT pk_repositories PRIMARY KEY (id),
    CONSTRAINT fk_repositories_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uk_repositories_user_full_name UNIQUE (user_id, full_name)
);

CREATE INDEX idx_repositories_user_id ON repositories (user_id);

CREATE TABLE repository_files (
    id VARCHAR(36) NOT NULL,
    repository_id VARCHAR(36) NOT NULL,
    file_path VARCHAR(700) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    file_extension VARCHAR(40),
    blob_sha VARCHAR(64) NOT NULL,
    file_size BIGINT NOT NULL,
    detected_language VARCHAR(80),
    file_content LONGTEXT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_repository_files PRIMARY KEY (id),
    CONSTRAINT fk_repository_files_repository FOREIGN KEY (repository_id) REFERENCES repositories (id) ON DELETE CASCADE,
    CONSTRAINT uk_repository_files_repo_path UNIQUE (repository_id, file_path)
);

CREATE INDEX idx_repository_files_repo_id ON repository_files (repository_id);
CREATE INDEX idx_repository_files_repo_lang ON repository_files (repository_id, detected_language);
