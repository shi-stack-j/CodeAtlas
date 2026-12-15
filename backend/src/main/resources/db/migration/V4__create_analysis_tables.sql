CREATE TABLE analysis_runs (
    id VARCHAR(36) NOT NULL,
    repository_id VARCHAR(36) NOT NULL,
    status VARCHAR(40) NOT NULL,
    total_java_files INT NOT NULL DEFAULT 0,
    parsed_files INT NOT NULL DEFAULT 0,
    failed_files INT NOT NULL DEFAULT 0,
    total_classes INT NOT NULL DEFAULT 0,
    total_interfaces INT NOT NULL DEFAULT 0,
    total_enums INT NOT NULL DEFAULT 0,
    total_records INT NOT NULL DEFAULT 0,
    total_types INT NOT NULL DEFAULT 0,
    total_methods INT NOT NULL DEFAULT 0,
    total_constructors INT NOT NULL DEFAULT 0,
    total_fields INT NOT NULL DEFAULT 0,
    started_at TIMESTAMP(6) NOT NULL,
    completed_at TIMESTAMP(6) NULL,
    error_summary TEXT NULL,
    CONSTRAINT pk_analysis_runs PRIMARY KEY (id),
    CONSTRAINT fk_analysis_runs_repository FOREIGN KEY (repository_id) REFERENCES repositories (id) ON DELETE CASCADE
);

CREATE INDEX idx_analysis_runs_repo_started ON analysis_runs (repository_id, started_at);

CREATE TABLE analyzed_java_files (
    id VARCHAR(36) NOT NULL,
    analysis_run_id VARCHAR(36) NOT NULL,
    repository_file_id VARCHAR(36) NULL,
    file_path VARCHAR(700) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    package_name VARCHAR(255) NULL,
    line_count INT NOT NULL DEFAULT 0,
    class_count INT NOT NULL DEFAULT 0,
    interface_count INT NOT NULL DEFAULT 0,
    enum_count INT NOT NULL DEFAULT 0,
    record_count INT NOT NULL DEFAULT 0,
    method_count INT NOT NULL DEFAULT 0,
    constructor_count INT NOT NULL DEFAULT 0,
    field_count INT NOT NULL DEFAULT 0,
    imports_summary TEXT NULL,
    parsing_status VARCHAR(30) NOT NULL,
    parsing_error TEXT NULL,
    CONSTRAINT pk_analyzed_java_files PRIMARY KEY (id),
    CONSTRAINT fk_analyzed_files_run FOREIGN KEY (analysis_run_id) REFERENCES analysis_runs (id) ON DELETE CASCADE,
    CONSTRAINT fk_analyzed_files_repo_file FOREIGN KEY (repository_file_id) REFERENCES repository_files (id) ON DELETE SET NULL
);

CREATE INDEX idx_analyzed_files_run_id ON analyzed_java_files (analysis_run_id);

CREATE TABLE code_symbols (
    id VARCHAR(36) NOT NULL,
    analysis_run_id VARCHAR(36) NOT NULL,
    file_analysis_id VARCHAR(36) NOT NULL,
    symbol_name VARCHAR(255) NOT NULL,
    qualified_name VARCHAR(500) NULL,
    symbol_type VARCHAR(40) NOT NULL,
    modifiers VARCHAR(255) NULL,
    return_or_field_type VARCHAR(500) NULL,
    parameters_summary VARCHAR(1000) NULL,
    parent_symbol_id VARCHAR(36) NULL,
    parent_symbol_name VARCHAR(255) NULL,
    annotations TEXT NULL,
    spring_annotations TEXT NULL,
    start_line INT NOT NULL DEFAULT 0,
    end_line INT NOT NULL DEFAULT 0,
    CONSTRAINT pk_code_symbols PRIMARY KEY (id),
    CONSTRAINT fk_code_symbols_run FOREIGN KEY (analysis_run_id) REFERENCES analysis_runs (id) ON DELETE CASCADE,
    CONSTRAINT fk_code_symbols_file FOREIGN KEY (file_analysis_id) REFERENCES analyzed_java_files (id) ON DELETE CASCADE
);

CREATE INDEX idx_code_symbols_run_id ON code_symbols (analysis_run_id);
CREATE INDEX idx_code_symbols_run_type ON code_symbols (analysis_run_id, symbol_type);
CREATE INDEX idx_code_symbols_run_name ON code_symbols (analysis_run_id, symbol_name);

CREATE TABLE code_relationships (
    id VARCHAR(36) NOT NULL,
    analysis_run_id VARCHAR(36) NOT NULL,
    source_symbol VARCHAR(500) NOT NULL,
    target_name VARCHAR(500) NOT NULL,
    target_qualified_name VARCHAR(500) NULL,
    relationship_type VARCHAR(50) NOT NULL,
    resolution_status VARCHAR(30) NOT NULL,
    CONSTRAINT pk_code_relationships PRIMARY KEY (id),
    CONSTRAINT fk_code_relationships_run FOREIGN KEY (analysis_run_id) REFERENCES analysis_runs (id) ON DELETE CASCADE
);

CREATE INDEX idx_code_rel_run_id ON code_relationships (analysis_run_id);
