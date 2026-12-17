package com.codeatlas.dto;

import com.codeatlas.entity.CodeSymbol;
import com.codeatlas.entity.SymbolType;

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
    public CodeSymbolResponse(
            UUID id,
            UUID fileAnalysisId,
            String filePath,
            String symbolName,
            String qualifiedName,
            SymbolType symbolType,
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
        this(
                id,
                fileAnalysisId,
                filePath,
                symbolName,
                qualifiedName,
                symbolType != null ? symbolType.name() : null,
                modifiers,
                returnOrFieldType,
                parametersSummary,
                parentSymbolId,
                parentSymbolName,
                annotations,
                springAnnotations,
                startLine,
                endLine
        );
    }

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

