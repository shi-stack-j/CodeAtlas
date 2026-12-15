package com.codeatlas.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * Indexed source-code file belonging to a connected repository.
 */
@Entity
@Table(
        name = "repository_files",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_repository_files_repo_path", columnNames = {"repository_id", "file_path"})
        },
        indexes = {
                @Index(name = "idx_repository_files_repo_id", columnList = "repository_id"),
                @Index(name = "idx_repository_files_repo_lang", columnList = "repository_id, detected_language")
        }
)
public class RepositoryFile {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "repository_id", nullable = false, foreignKey = @ForeignKey(name = "fk_repository_files_repository"))
    private CodeRepository repository;

    @Column(name = "file_path", nullable = false, length = 700)
    private String filePath;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(name = "file_extension", length = 40)
    private String fileExtension;

    @Column(name = "blob_sha", nullable = false, length = 64)
    private String blobSha;

    @Column(name = "file_size", nullable = false)
    private long fileSize;

    @Column(name = "detected_language", length = 80)
    private String detectedLanguage;

    @Column(name = "file_content", nullable = false, columnDefinition = "LONGTEXT")
    private String fileContent;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public CodeRepository getRepository() {
        return repository;
    }

    public void setRepository(CodeRepository repository) {
        this.repository = repository;
    }

    public String getFilePath() {
        return filePath;
    }

    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public String getFileExtension() {
        return fileExtension;
    }

    public void setFileExtension(String fileExtension) {
        this.fileExtension = fileExtension;
    }

    public String getBlobSha() {
        return blobSha;
    }

    public void setBlobSha(String blobSha) {
        this.blobSha = blobSha;
    }

    public long getFileSize() {
        return fileSize;
    }

    public void setFileSize(long fileSize) {
        this.fileSize = fileSize;
    }

    public String getDetectedLanguage() {
        return detectedLanguage;
    }

    public void setDetectedLanguage(String detectedLanguage) {
        this.detectedLanguage = detectedLanguage;
    }

    public String getFileContent() {
        return fileContent;
    }

    public void setFileContent(String fileContent) {
        this.fileContent = fileContent;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
