package com.codeatlas.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

/**
 * Structural or behavioral dependency edge extracted from JavaParser AST.
 */
@Entity
@Table(
        name = "code_relationships",
        indexes = {
                @Index(name = "idx_code_rel_run_id", columnList = "analysis_run_id")
        }
)
public class CodeRelationship {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "analysis_run_id", nullable = false, foreignKey = @ForeignKey(name = "fk_code_relationships_run"))
    private AnalysisRun analysisRun;

    @Column(name = "source_symbol", nullable = false, length = 500)
    private String sourceSymbol;

    @Column(name = "target_name", nullable = false, length = 500)
    private String targetName;

    @Column(name = "target_qualified_name", length = 500)
    private String targetQualifiedName;

    @Enumerated(EnumType.STRING)
    @Column(name = "relationship_type", nullable = false, length = 50)
    private RelationshipType relationshipType;

    @Enumerated(EnumType.STRING)
    @Column(name = "resolution_status", nullable = false, length = 30)
    private ResolutionStatus resolutionStatus;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public AnalysisRun getAnalysisRun() { return analysisRun; }
    public void setAnalysisRun(AnalysisRun analysisRun) { this.analysisRun = analysisRun; }
    public String getSourceSymbol() { return sourceSymbol; }
    public void setSourceSymbol(String sourceSymbol) { this.sourceSymbol = sourceSymbol; }
    public String getTargetName() { return targetName; }
    public void setTargetName(String targetName) { this.targetName = targetName; }
    public String getTargetQualifiedName() { return targetQualifiedName; }
    public void setTargetQualifiedName(String targetQualifiedName) { this.targetQualifiedName = targetQualifiedName; }
    public RelationshipType getRelationshipType() { return relationshipType; }
    public void setRelationshipType(RelationshipType relationshipType) { this.relationshipType = relationshipType; }
    public ResolutionStatus getResolutionStatus() { return resolutionStatus; }
    public void setResolutionStatus(ResolutionStatus resolutionStatus) { this.resolutionStatus = resolutionStatus; }
}
