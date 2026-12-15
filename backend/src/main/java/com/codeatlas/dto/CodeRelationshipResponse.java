package com.codeatlas.dto;

import com.codeatlas.entity.CodeRelationship;

import java.util.UUID;

/**
 * Extracted type or invocation dependency edge DTO.
 */
public record CodeRelationshipResponse(
        UUID id,
        String sourceSymbol,
        String targetName,
        String targetQualifiedName,
        String relationshipType,
        String resolutionStatus
) {
    public static CodeRelationshipResponse from(CodeRelationship rel) {
        return new CodeRelationshipResponse(
                rel.getId(),
                rel.getSourceSymbol(),
                rel.getTargetName(),
                rel.getTargetQualifiedName(),
                rel.getRelationshipType().name(),
                rel.getResolutionStatus().name()
        );
    }
}

