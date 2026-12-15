package com.codeatlas.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

/**
 * Extracted Java type, constructor, method, or field symbol from JavaParser AST.
 */
@Entity
@Table(
        name = "code_symbols",
        indexes = {
                @Index(name = "idx_code_symbols_run_id", columnList = "analysis_run_id"),
                @Index(name = "idx_code_symbols_run_type", columnList = "analysis_run_id, symbol_type"),
                @Index(name = "idx_code_symbols_run_name", columnList = "analysis_run_id, symbol_name")
        }
)
public class CodeSymbol {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "analysis_run_id", nullable = false, foreignKey = @ForeignKey(name = "fk_code_symbols_run"))
    private AnalysisRun analysisRun;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "file_analysis_id", nullable = false, foreignKey = @ForeignKey(name = "fk_code_symbols_file"))
    private AnalyzedJavaFile fileAnalysis;

    @Column(name = "symbol_name", nullable = false, length = 255)
    private String symbolName;

    @Column(name = "qualified_name", length = 500)
    private String qualifiedName;

    @Enumerated(EnumType.STRING)
    @Column(name = "symbol_type", nullable = false, length = 40)
    private SymbolType symbolType;

    @Column(name = "modifiers", length = 255)
    private String modifiers;

    @Column(name = "return_or_field_type", length = 500)
    private String returnOrFieldType;

    @Column(name = "parameters_summary", length = 1000)
    private String parametersSummary;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "parent_symbol_id", length = 36)
    private UUID parentSymbolId;

    @Column(name = "parent_symbol_name", length = 255)
    private String parentSymbolName;

    @Column(name = "annotations", columnDefinition = "TEXT")
    private String annotations;

    @Column(name = "spring_annotations", columnDefinition = "TEXT")
    private String springAnnotations;

    @Column(name = "start_line", nullable = false)
    private int startLine;

    @Column(name = "end_line", nullable = false)
    private int endLine;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public AnalysisRun getAnalysisRun() { return analysisRun; }
    public void setAnalysisRun(AnalysisRun analysisRun) { this.analysisRun = analysisRun; }
    public AnalyzedJavaFile getFileAnalysis() { return fileAnalysis; }
    public void setFileAnalysis(AnalyzedJavaFile fileAnalysis) { this.fileAnalysis = fileAnalysis; }
    public String getSymbolName() { return symbolName; }
    public void setSymbolName(String symbolName) { this.symbolName = symbolName; }
    public String getQualifiedName() { return qualifiedName; }
    public void setQualifiedName(String qualifiedName) { this.qualifiedName = qualifiedName; }
    public SymbolType getSymbolType() { return symbolType; }
    public void setSymbolType(SymbolType symbolType) { this.symbolType = symbolType; }
    public String getModifiers() { return modifiers; }
    public void setModifiers(String modifiers) { this.modifiers = modifiers; }
    public String getReturnOrFieldType() { return returnOrFieldType; }
    public void setReturnOrFieldType(String returnOrFieldType) { this.returnOrFieldType = returnOrFieldType; }
    public String getParametersSummary() { return parametersSummary; }
    public void setParametersSummary(String parametersSummary) { this.parametersSummary = parametersSummary; }
    public UUID getParentSymbolId() { return parentSymbolId; }
    public void setParentSymbolId(UUID parentSymbolId) { this.parentSymbolId = parentSymbolId; }
    public String getParentSymbolName() { return parentSymbolName; }
    public void setParentSymbolName(String parentSymbolName) { this.parentSymbolName = parentSymbolName; }
    public String getAnnotations() { return annotations; }
    public void setAnnotations(String annotations) { this.annotations = annotations; }
    public String getSpringAnnotations() { return springAnnotations; }
    public void setSpringAnnotations(String springAnnotations) { this.springAnnotations = springAnnotations; }
    public int getStartLine() { return startLine; }
    public void setStartLine(int startLine) { this.startLine = startLine; }
    public int getEndLine() { return endLine; }
    public void setEndLine(int endLine) { this.endLine = endLine; }
}
