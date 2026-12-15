package com.codeatlas.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

/**
 * Per-file JavaParser AST analysis result and structural counts.
 */
@Entity
@Table(
        name = "analyzed_java_files",
        indexes = {
                @Index(name = "idx_analyzed_files_run_id", columnList = "analysis_run_id")
        }
)
public class AnalyzedJavaFile {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "analysis_run_id", nullable = false, foreignKey = @ForeignKey(name = "fk_analyzed_files_run"))
    private AnalysisRun analysisRun;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "repository_file_id", length = 36)
    private UUID repositoryFileId;

    @Column(name = "file_path", nullable = false, length = 700)
    private String filePath;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(name = "package_name", length = 255)
    private String packageName;

    @Column(name = "line_count", nullable = false)
    private int lineCount;

    @Column(name = "class_count", nullable = false)
    private int classCount;

    @Column(name = "interface_count", nullable = false)
    private int interfaceCount;

    @Column(name = "enum_count", nullable = false)
    private int enumCount;

    @Column(name = "record_count", nullable = false)
    private int recordCount;

    @Column(name = "method_count", nullable = false)
    private int methodCount;

    @Column(name = "constructor_count", nullable = false)
    private int constructorCount;

    @Column(name = "field_count", nullable = false)
    private int fieldCount;

    @Column(name = "imports_summary", columnDefinition = "TEXT")
    private String importsSummary;

    @Enumerated(EnumType.STRING)
    @Column(name = "parsing_status", nullable = false, length = 30)
    private ParsingStatus parsingStatus;

    @Column(name = "parsing_error", columnDefinition = "TEXT")
    private String parsingError;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public AnalysisRun getAnalysisRun() { return analysisRun; }
    public void setAnalysisRun(AnalysisRun analysisRun) { this.analysisRun = analysisRun; }
    public UUID getRepositoryFileId() { return repositoryFileId; }
    public void setRepositoryFileId(UUID repositoryFileId) { this.repositoryFileId = repositoryFileId; }
    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public String getPackageName() { return packageName; }
    public void setPackageName(String packageName) { this.packageName = packageName; }
    public int getLineCount() { return lineCount; }
    public void setLineCount(int lineCount) { this.lineCount = lineCount; }
    public int getClassCount() { return classCount; }
    public void setClassCount(int classCount) { this.classCount = classCount; }
    public int getInterfaceCount() { return interfaceCount; }
    public void setInterfaceCount(int interfaceCount) { this.interfaceCount = interfaceCount; }
    public int getEnumCount() { return enumCount; }
    public void setEnumCount(int enumCount) { this.enumCount = enumCount; }
    public int getRecordCount() { return recordCount; }
    public void setRecordCount(int recordCount) { this.recordCount = recordCount; }
    public int getMethodCount() { return methodCount; }
    public void setMethodCount(int methodCount) { this.methodCount = methodCount; }
    public int getConstructorCount() { return constructorCount; }
    public void setConstructorCount(int constructorCount) { this.constructorCount = constructorCount; }
    public int getFieldCount() { return fieldCount; }
    public void setFieldCount(int fieldCount) { this.fieldCount = fieldCount; }
    public String getImportsSummary() { return importsSummary; }
    public void setImportsSummary(String importsSummary) { this.importsSummary = importsSummary; }
    public ParsingStatus getParsingStatus() { return parsingStatus; }
    public void setParsingStatus(ParsingStatus parsingStatus) { this.parsingStatus = parsingStatus; }
    public String getParsingError() { return parsingError; }
    public void setParsingError(String parsingError) { this.parsingError = parsingError; }
}
