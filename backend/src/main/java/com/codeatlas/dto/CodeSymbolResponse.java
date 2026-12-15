package com.codeatlas.dto;

import com.codeatlas.entity.CodeSymbol;

import java.util.UUID;

/**
 * Extracted Java symbol DTO (types, methods, constructors, fields).
 */
public record CodeSymbolResponse(
        UUID id,
        UUID fileAnalysisId,
        String filePath,
        String symbolName,
        String qualifiedName,
        String symbolType,
        String modifiers,
        String returnOrFieldType,
        String parametersSummary,
        UUID parentSymbolId,
        String parentSymbolName,
        String annotations,
        String springAnnotations,
        int startLine,
        int endLine
) {
    public static CodeSymbolResponse from(CodeSymbol symbol) {
        return new CodeSymbolResponse(
                symbol.getId(),
                symbol.getFileAnalysis().getId(),
                symbol.getFileAnalysis().getFilePath(),
                symbol.getSymbolName(),
                symbol.getQualifiedName(),
                symbol.getSymbolType().name(),
                symbol.getModifiers(),
                symbol.getReturnOrFieldType(),
                symbol.getParametersSummary(),
                symbol.getParentSymbolId(),
                symbol.getParentSymbolName(),
                symbol.getAnnotations(),
                symbol.getSpringAnnotations(),
                symbol.getStartLine(),
                symbol.getEndLine()
        );
    }
}

