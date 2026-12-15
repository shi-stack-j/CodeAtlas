package com.codeatlas.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * Tracks a JavaParser static analysis execution and aggregated metrics for a repository.
 */
@Entity
@Table(
        name = "analysis_runs",
        indexes = {
                @Index(name = "idx_analysis_runs_repo_started", columnList = "repository_id, started_at")
        }
)
public class AnalysisRun {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "repository_id", nullable = false, foreignKey = @ForeignKey(name = "fk_analysis_runs_repository"))
    private CodeRepository repository;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 40)
    private AnalysisStatus status = AnalysisStatus.PENDING;

    @Column(name = "total_java_files", nullable = false)
    private int totalJavaFiles;

    @Column(name = "parsed_files", nullable = false)
    private int parsedFiles;

    @Column(name = "failed_files", nullable = false)
    private int failedFiles;

    @Column(name = "total_classes", nullable = false)
    private int totalClasses;

    @Column(name = "total_interfaces", nullable = false)
    private int totalInterfaces;

    @Column(name = "total_enums", nullable = false)
    private int totalEnums;

    @Column(name = "total_records", nullable = false)
    private int totalRecords;

    @Column(name = "total_types", nullable = false)
    private int totalTypes;

    @Column(name = "total_methods", nullable = false)
    private int totalMethods;

    @Column(name = "total_constructors", nullable = false)
    private int totalConstructors;

    @Column(name = "total_fields", nullable = false)
    private int totalFields;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "error_summary", columnDefinition = "TEXT")
    private String errorSummary;

    @PrePersist
    void onCreate() {
        if (this.startedAt == null) {
            this.startedAt = Instant.now();
        }
        if (this.status == null) {
            this.status = AnalysisStatus.PENDING;
        }
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public CodeRepository getRepository() { return repository; }
    public void setRepository(CodeRepository repository) { this.repository = repository; }
    public AnalysisStatus getStatus() { return status; }
    public void setStatus(AnalysisStatus status) { this.status = status; }
    public int getTotalJavaFiles() { return totalJavaFiles; }
    public void setTotalJavaFiles(int totalJavaFiles) { this.totalJavaFiles = totalJavaFiles; }
    public int getParsedFiles() { return parsedFiles; }
    public void setParsedFiles(int parsedFiles) { this.parsedFiles = parsedFiles; }
    public int getFailedFiles() { return failedFiles; }
    public void setFailedFiles(int failedFiles) { this.failedFiles = failedFiles; }
    public int getTotalClasses() { return totalClasses; }
    public void setTotalClasses(int totalClasses) { this.totalClasses = totalClasses; }
    public int getTotalInterfaces() { return totalInterfaces; }
    public void setTotalInterfaces(int totalInterfaces) { this.totalInterfaces = totalInterfaces; }
    public int getTotalEnums() { return totalEnums; }
    public void setTotalEnums(int totalEnums) { this.totalEnums = totalEnums; }
    public int getTotalRecords() { return totalRecords; }
    public void setTotalRecords(int totalRecords) { this.totalRecords = totalRecords; }
    public int getTotalTypes() { return totalTypes; }
    public void setTotalTypes(int totalTypes) { this.totalTypes = totalTypes; }
    public int getTotalMethods() { return totalMethods; }
    public void setTotalMethods(int totalMethods) { this.totalMethods = totalMethods; }
    public int getTotalConstructors() { return totalConstructors; }
    public void setTotalConstructors(int totalConstructors) { this.totalConstructors = totalConstructors; }
    public int getTotalFields() { return totalFields; }
    public void setTotalFields(int totalFields) { this.totalFields = totalFields; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public String getErrorSummary() { return errorSummary; }
    public void setErrorSummary(String errorSummary) { this.errorSummary = errorSummary; }
}
