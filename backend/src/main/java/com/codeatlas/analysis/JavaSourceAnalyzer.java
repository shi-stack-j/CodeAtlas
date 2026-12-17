package com.codeatlas.analysis;

import com.codeatlas.entity.ParsingStatus;
import com.codeatlas.entity.RelationshipType;
import com.codeatlas.entity.RepositoryFile;
import com.codeatlas.entity.ResolutionStatus;
import com.codeatlas.entity.SymbolType;
import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.ImportDeclaration;
import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.*;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.type.Type;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Pure AST analyzer built on JavaParser for Java 21 repositories.
 * Never compiles or executes target repository code.
 */
@Component
public class JavaSourceAnalyzer {

    private static final Set<String> SPRING_ANNOTATIONS = Set.of(
            "SpringBootApplication",
            "RestController",
            "Controller",
            "Service",
            "Repository",
            "Component",
            "Configuration",
            "Bean",
            "Autowired",
            "Entity",
            "RestControllerAdvice",
            "RequestMapping",
            "GetMapping",
            "PostMapping",
            "PutMapping",
            "PatchMapping",
            "DeleteMapping"
    );

    private static final Set<String> PRIMITIVE_OR_TRIVIAL_TYPES = Set.of(
            "void", "boolean", "byte", "short", "int", "long", "float", "double", "char",
            "String", "Object", "Integer", "Long", "Double", "Float", "Boolean", "Byte",
            "Short", "Character", "Void", "List", "Set", "Map", "Collection", "Optional",
            "UUID", "BigDecimal", "Instant", "LocalDate", "LocalDateTime", "ResponseEntity"
    );

    public record ExtractedImport(String name, boolean isStatic, boolean isWildcard) {
        public String formatted() {
            return (isStatic ? "static " : "") + name + (isWildcard ? ".*" : "");
        }
    }

    public record ExtractedSymbol(
            String tempId,
            String parentTempId,
            String parentSymbolName,
            String symbolName,
            String qualifiedName,
            SymbolType symbolType,
            String modifiers,
            String returnOrFieldType,
            String parametersSummary,
            String annotations,
            String springAnnotations,
            int startLine,
            int endLine
    ) {
    }

    public record ExtractedRelationship(
            String sourceSymbol,
            String targetName,
            String targetQualifiedName,
            RelationshipType relationshipType,
            ResolutionStatus resolutionStatus
    ) {
    }

    public record AnalyzedFileResult(
            UUID repositoryFileId,
            String filePath,
            String fileName,
            String packageName,
            int lineCount,
            int classCount,
            int interfaceCount,
            int enumCount,
            int recordCount,
            int methodCount,
            int constructorCount,
            int fieldCount,
            String importsSummary,
            ParsingStatus parsingStatus,
            String parsingError,
            List<ExtractedSymbol> symbols
    ) {
    }

    public record RepositoryAnalysisOutput(
            List<AnalyzedFileResult> files,
            List<ExtractedRelationship> relationships
    ) {
    }

    private record ParsedUnit(
            RepositoryFile sourceFile,
            CompilationUnit cu,
            int lineCount,
            String packageName,
            List<ExtractedImport> imports,
            Map<String, String> explicitImports,
            Set<String> wildcardImports,
            Set<String> localDeclaredFqns
    ) {
    }

    private record FirstPassOutcome(
            AnalyzedFileResult failedResult,
            ParsedUnit parsedUnit,
            List<String> typeNamesForIndex,
            Set<String> fqnsForIndex
    ) {
    }

    private static final ThreadLocal<JavaParser> THREAD_LOCAL_PARSER = ThreadLocal.withInitial(() ->
            new JavaParser(new ParserConfiguration().setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_21))
    );

    public RepositoryAnalysisOutput analyze(List<RepositoryFile> javaFiles) {
        if (javaFiles == null || javaFiles.isEmpty()) {
            return new RepositoryAnalysisOutput(List.of(), List.of());
        }

        // Pass 1: parse each file safely (concurrently for multi-file repos) while preserving input order
        List<FirstPassOutcome> firstPass = javaFiles.size() >= 8
                ? javaFiles.parallelStream().map(this::parseSingleFile).toList()
                : javaFiles.stream().map(this::parseSingleFile).toList();

        List<AnalyzedFileResult> results = new ArrayList<>(javaFiles.size());
        List<ParsedUnit> parsedUnits = new ArrayList<>(javaFiles.size());
        Map<String, Set<String>> repoTypesBySimpleName = new HashMap<>();
        Set<String> allRepoFqns = new HashSet<>();

        for (FirstPassOutcome outcome : firstPass) {
            if (outcome.failedResult() != null) {
                results.add(outcome.failedResult());
                continue;
            }
            ParsedUnit unit = outcome.parsedUnit();
            for (TypeDeclaration<?> type : unit.cu().getTypes()) {
                registerTypeHierarchy(
                        type, unit.packageName(), null,
                        repoTypesBySimpleName, allRepoFqns, unit.localDeclaredFqns()
                );
            }
            parsedUnits.add(unit);
        }

        // Pass 2: extract symbols, Spring annotations, and dependency relationships; release ASTs progressively
        Set<ExtractedRelationship> deduplicatedRelationships = new LinkedHashSet<>();

        for (int i = 0; i < parsedUnits.size(); i++) {
            ParsedUnit unit = parsedUnits.get(i);
            List<ExtractedSymbol> fileSymbols = new ArrayList<>();
            Counters counters = new Counters();

            for (TypeDeclaration<?> type : unit.cu().getTypes()) {
                extractType(
                        type,
                        unit,
                        null,
                        null,
                        fileSymbols,
                        counters,
                        deduplicatedRelationships,
                        repoTypesBySimpleName,
                        allRepoFqns
                );
            }

            String importsSummary = unit.imports().stream()
                    .map(ExtractedImport::formatted)
                    .collect(Collectors.joining("\n"));

            results.add(new AnalyzedFileResult(
                    unit.sourceFile().getId(),
                    unit.sourceFile().getFilePath(),
                    unit.sourceFile().getFileName(),
                    unit.packageName(),
                    unit.lineCount(),
                    counters.classes,
                    counters.interfaces,
                    counters.enums,
                    counters.records,
                    counters.methods,
                    counters.constructors,
                    counters.fields,
                    truncate(importsSummary, 8000),
                    ParsingStatus.PARSED,
                    null,
                    fileSymbols
            ));

            // Release CompilationUnit AST reference as soon as extraction finishes
            parsedUnits.set(i, null);
        }

        return new RepositoryAnalysisOutput(results, new ArrayList<>(deduplicatedRelationships));
    }

    private FirstPassOutcome parseSingleFile(RepositoryFile file) {
        String content = file.getFileContent() != null ? file.getFileContent() : "";
        int lineCount = countLines(content);

        try {
            JavaParser parser = THREAD_LOCAL_PARSER.get();
            ParseResult<CompilationUnit> parseResult = parser.parse(content);
            if (!parseResult.isSuccessful() || parseResult.getResult().isEmpty()) {
                String problemSummary = parseResult.getProblems().stream()
                        .limit(3)
                        .map(p -> p.getMessage())
                        .collect(Collectors.joining("; "));
                if (problemSummary.isBlank()) {
                    problemSummary = "Syntax error while parsing Java source file";
                }
                return new FirstPassOutcome(failedFile(file, lineCount, truncate(problemSummary, 1000)), null, List.of(), Set.of());
            }

            CompilationUnit cu = parseResult.getResult().get();
            String packageName = cu.getPackageDeclaration()
                    .map(pd -> pd.getNameAsString())
                    .orElse("");

            List<ExtractedImport> imports = new ArrayList<>();
            Map<String, String> explicitImports = new HashMap<>();
            Set<String> wildcardImports = new HashSet<>();

            for (ImportDeclaration imp : cu.getImports()) {
                String impName = imp.getNameAsString();
                boolean isStatic = imp.isStatic();
                boolean isAsterisk = imp.isAsterisk();
                imports.add(new ExtractedImport(impName, isStatic, isAsterisk));

                if (!isStatic && !isAsterisk) {
                    String simple = simpleNameOf(impName);
                    explicitImports.put(simple, impName);
                } else if (!isStatic) {
                    wildcardImports.add(impName);
                }
            }

            ParsedUnit unit = new ParsedUnit(
                    file, cu, lineCount, packageName, imports, explicitImports, wildcardImports, new HashSet<>()
            );
            return new FirstPassOutcome(null, unit, List.of(), Set.of());
        } catch (Throwable ex) {
            return new FirstPassOutcome(
                    failedFile(file, lineCount, truncate("Parser failure: " + ex.getMessage(), 1000)),
                    null, List.of(), Set.of()
            );
        }
    }

    private void registerTypeHierarchy(
            TypeDeclaration<?> type,
            String packageName,
            String enclosingFqn,
            Map<String, Set<String>> repoTypesBySimpleName,
            Set<String> allRepoFqns,
            Set<String> localFqns
    ) {
        String name = type.getNameAsString();
        String fqn = enclosingFqn != null
                ? enclosingFqn + "." + name
                : (packageName.isEmpty() ? name : packageName + "." + name);

        allRepoFqns.add(fqn);
        localFqns.add(fqn);
        repoTypesBySimpleName.computeIfAbsent(name, k -> new LinkedHashSet<>()).add(fqn);

        for (BodyDeclaration<?> member : type.getMembers()) {
            if (member instanceof TypeDeclaration<?> nested) {
                registerTypeHierarchy(nested, packageName, fqn, repoTypesBySimpleName, allRepoFqns, localFqns);
            }
        }
    }

    private void extractType(
            TypeDeclaration<?> type,
            ParsedUnit unit,
            String parentTempId,
            String enclosingFqn,
            List<ExtractedSymbol> symbols,
            Counters counters,
            Set<ExtractedRelationship> relationships,
            Map<String, Set<String>> repoTypesBySimpleName,
            Set<String> allRepoFqns
    ) {
        String typeName = type.getNameAsString();
        String qualifiedName = enclosingFqn != null
                ? enclosingFqn + "." + typeName
                : (unit.packageName().isEmpty() ? typeName : unit.packageName() + "." + typeName);

        SymbolType kind = resolveSymbolType(type);
        switch (kind) {
            case CLASS -> counters.classes++;
            case INTERFACE -> counters.interfaces++;
            case ENUM -> counters.enums++;
            case RECORD -> counters.records++;
            default -> {
            }
        }

        String tempId = UUID.randomUUID().toString();
        String modifiers = formatModifiers(type.getModifiers());
        AnnotationSummary annSummary = summarizeAnnotations(type.getAnnotations());
        String typeParams = extractTypeParametersSummary(type);

        symbols.add(new ExtractedSymbol(
                tempId,
                parentTempId,
                enclosingFqn != null ? simpleNameOf(enclosingFqn) : null,
                typeName,
                qualifiedName,
                kind,
                modifiers,
                typeParams,
                null,
                annSummary.all(),
                annSummary.springOnly(),
                startLine(type),
                endLine(type)
        ));

        // Build field/variable type map for scope resolution in method calls
        Map<String, String> fieldTypesByVarName = new HashMap<>();

        // Inheritance & interface implementation
        if (type instanceof ClassOrInterfaceDeclaration cid) {
            for (ClassOrInterfaceType ext : cid.getExtendedTypes()) {
                RelationshipType relType = cid.isInterface() ? RelationshipType.EXTENDS : RelationshipType.EXTENDS;
                addTypeRelationship(qualifiedName, ext.getNameWithScope(), relType, unit,
                        repoTypesBySimpleName, allRepoFqns, relationships);
            }
            for (ClassOrInterfaceType impl : cid.getImplementedTypes()) {
                addTypeRelationship(qualifiedName, impl.getNameWithScope(), RelationshipType.IMPLEMENTS, unit,
                        repoTypesBySimpleName, allRepoFqns, relationships);
            }
        } else if (type instanceof EnumDeclaration ed) {
            for (ClassOrInterfaceType impl : ed.getImplementedTypes()) {
                addTypeRelationship(qualifiedName, impl.getNameWithScope(), RelationshipType.IMPLEMENTS, unit,
                        repoTypesBySimpleName, allRepoFqns, relationships);
            }
        } else if (type instanceof RecordDeclaration rd) {
            for (ClassOrInterfaceType impl : rd.getImplementedTypes()) {
                addTypeRelationship(qualifiedName, impl.getNameWithScope(), RelationshipType.IMPLEMENTS, unit,
                        repoTypesBySimpleName, allRepoFqns, relationships);
            }
            for (Parameter param : rd.getParameters()) {
                fieldTypesByVarName.put(param.getNameAsString(), param.getTypeAsString());
                extractTypeDependencies(qualifiedName, param.getType(), RelationshipType.FIELD_DEPENDENCY,
                        unit, repoTypesBySimpleName, allRepoFqns, relationships);
            }
        }

        // First collect fields so method invocation scope lookups see all fields in this type
        for (FieldDeclaration field : type.getFields()) {
            String fieldMods = formatModifiers(field.getModifiers());
            AnnotationSummary fieldAnns = summarizeAnnotations(field.getAnnotations());
            String fieldType = field.getElementType().asString();

            for (VariableDeclarator var : field.getVariables()) {
                counters.fields++;
                String varType = var.getTypeAsString();
                fieldTypesByVarName.put(var.getNameAsString(), varType);

                symbols.add(new ExtractedSymbol(
                        UUID.randomUUID().toString(),
                        tempId,
                        typeName,
                        var.getNameAsString(),
                        qualifiedName + "#" + var.getNameAsString(),
                        SymbolType.FIELD,
                        fieldMods,
                        truncate(varType, 500),
                        null,
                        fieldAnns.all(),
                        fieldAnns.springOnly(),
                        startLine(field),
                        endLine(field)
                ));

                extractTypeDependencies(qualifiedName, var.getType(), RelationshipType.FIELD_DEPENDENCY,
                        unit, repoTypesBySimpleName, allRepoFqns, relationships);
            }
            if (field.getVariables().isEmpty()) {
                extractTypeDependencies(qualifiedName, field.getCommonType(), RelationshipType.FIELD_DEPENDENCY,
                        unit, repoTypesBySimpleName, allRepoFqns, relationships);
            }
        }

        // Constructors
        for (ConstructorDeclaration ctor : type.getConstructors()) {
            counters.constructors++;
            String ctorMods = formatModifiers(ctor.getModifiers());
            AnnotationSummary ctorAnns = summarizeAnnotations(ctor.getAnnotations());
            String paramsSummary = formatParameters(ctor.getParameters());

            symbols.add(new ExtractedSymbol(
                    UUID.randomUUID().toString(),
                    tempId,
                    typeName,
                    ctor.getNameAsString(),
                    qualifiedName + "#" + ctor.getNameAsString(),
                    SymbolType.CONSTRUCTOR,
                    ctorMods,
                    null,
                    truncate(paramsSummary, 1000),
                    ctorAnns.all(),
                    ctorAnns.springOnly(),
                    startLine(ctor),
                    endLine(ctor)
            ));

            Map<String, String> localScope = new HashMap<>(fieldTypesByVarName);
            for (Parameter p : ctor.getParameters()) {
                localScope.put(p.getNameAsString(), p.getTypeAsString());
                extractTypeDependencies(qualifiedName, p.getType(), RelationshipType.PARAMETER_DEPENDENCY,
                        unit, repoTypesBySimpleName, allRepoFqns, relationships);
            }
            extractBodyReferences(qualifiedName, ctor, localScope, unit, repoTypesBySimpleName, allRepoFqns, relationships);
        }

        // Methods
        for (MethodDeclaration method : type.getMethods()) {
            counters.methods++;
            String methodMods = formatModifiers(method.getModifiers());
            AnnotationSummary methodAnns = summarizeAnnotations(method.getAnnotations());
            String returnType = method.getTypeAsString();
            String paramsSummary = formatParameters(method.getParameters());

            symbols.add(new ExtractedSymbol(
                    UUID.randomUUID().toString(),
                    tempId,
                    typeName,
                    method.getNameAsString(),
                    qualifiedName + "#" + method.getNameAsString(),
                    SymbolType.METHOD,
                    methodMods,
                    truncate(returnType, 500),
                    truncate(paramsSummary, 1000),
                    methodAnns.all(),
                    methodAnns.springOnly(),
                    startLine(method),
                    endLine(method)
            ));

            extractTypeDependencies(qualifiedName, method.getType(), RelationshipType.RETURN_DEPENDENCY,
                    unit, repoTypesBySimpleName, allRepoFqns, relationships);

            Map<String, String> localScope = new HashMap<>(fieldTypesByVarName);
            for (Parameter p : method.getParameters()) {
                localScope.put(p.getNameAsString(), p.getTypeAsString());
                extractTypeDependencies(qualifiedName, p.getType(), RelationshipType.PARAMETER_DEPENDENCY,
                        unit, repoTypesBySimpleName, allRepoFqns, relationships);
            }

            extractBodyReferences(qualifiedName, method, localScope, unit, repoTypesBySimpleName, allRepoFqns, relationships);
        }

        // Nested types (classes, interfaces, enums, records)
        for (BodyDeclaration<?> member : type.getMembers()) {
            if (member instanceof TypeDeclaration<?> nested) {
                extractType(
                        nested,
                        unit,
                        tempId,
                        qualifiedName,
                        symbols,
                        counters,
                        relationships,
                        repoTypesBySimpleName,
                        allRepoFqns
                );
            }
        }
    }

    private void extractBodyReferences(
            String sourceSymbol,
            Node executableNode,
            Map<String, String> localScope,
            ParsedUnit unit,
            Map<String, Set<String>> repoTypesBySimpleName,
            Set<String> allRepoFqns,
            Set<ExtractedRelationship> relationships
    ) {
        // Single AST walk to gather local variable types, object creations, and method calls
        List<ObjectCreationExpr> creations = new ArrayList<>();
        List<MethodCallExpr> calls = new ArrayList<>();
        executableNode.walk(Node.TreeTraversal.PREORDER, node -> {
            if (node instanceof VariableDeclarator vd) {
                localScope.putIfAbsent(vd.getNameAsString(), vd.getTypeAsString());
            } else if (node instanceof ObjectCreationExpr oce) {
                creations.add(oce);
            } else if (node instanceof MethodCallExpr mce) {
                calls.add(mce);
            }
        });

        for (ObjectCreationExpr creation : creations) {
            String rawType = creation.getType().getNameWithScope();
            addTypeRelationship(sourceSymbol, rawType, RelationshipType.OBJECT_CREATION,
                    unit, repoTypesBySimpleName, allRepoFqns, relationships);
        }

        for (MethodCallExpr call : calls) {
            String methodName = call.getNameAsString();
            Optional<Expression> scopeOpt = call.getScope();

            if (scopeOpt.isEmpty()) {
                relationships.add(new ExtractedRelationship(
                        sourceSymbol,
                        truncate(methodName + "()", 500),
                        null,
                        RelationshipType.METHOD_INVOCATION,
                        ResolutionStatus.UNRESOLVED
                ));
                continue;
            }

            String scopeText = scopeOpt.get().toString();
            String textualTarget = truncate(scopeText + "." + methodName + "()", 500);
            String declaredScopeType = localScope.get(scopeText);

            if (declaredScopeType != null) {
                String resolvedOwner = resolveTypeFqn(
                        stripGenerics(declaredScopeType),
                        unit,
                        repoTypesBySimpleName,
                        allRepoFqns
                );
                if (resolvedOwner != null) {
                    relationships.add(new ExtractedRelationship(
                            sourceSymbol,
                            textualTarget,
                            truncate(resolvedOwner + "#" + methodName, 500),
                            RelationshipType.METHOD_INVOCATION,
                            ResolutionStatus.RESOLVED
                    ));
                    continue;
                }
            }

            // Also check static class invocation e.g. Order.createPending()
            String staticTargetFqn = resolveTypeFqn(scopeText, unit, repoTypesBySimpleName, allRepoFqns);
            if (staticTargetFqn != null) {
                relationships.add(new ExtractedRelationship(
                        sourceSymbol,
                        textualTarget,
                        truncate(staticTargetFqn + "#" + methodName, 500),
                        RelationshipType.METHOD_INVOCATION,
                        ResolutionStatus.RESOLVED
                ));
            } else {
                relationships.add(new ExtractedRelationship(
                        sourceSymbol,
                        textualTarget,
                        null,
                        RelationshipType.METHOD_INVOCATION,
                        ResolutionStatus.UNRESOLVED
                ));
            }
        }
    }

    private void extractTypeDependencies(
            String sourceSymbol,
            Type type,
            RelationshipType relType,
            ParsedUnit unit,
            Map<String, Set<String>> repoTypesBySimpleName,
            Set<String> allRepoFqns,
            Set<ExtractedRelationship> relationships
    ) {
        if (type == null || type.isVoidType() || type.isPrimitiveType()) {
            return;
        }
        List<ClassOrInterfaceType> classTypes = type.findAll(ClassOrInterfaceType.class);
        for (ClassOrInterfaceType cit : classTypes) {
            String nameWithScope = cit.getNameWithScope();
            if (PRIMITIVE_OR_TRIVIAL_TYPES.contains(simpleNameOf(nameWithScope))) {
                continue;
            }
            addTypeRelationship(sourceSymbol, nameWithScope, relType, unit,
                    repoTypesBySimpleName, allRepoFqns, relationships);
        }
    }

    private void addTypeRelationship(
            String sourceSymbol,
            String rawTargetName,
            RelationshipType relType,
            ParsedUnit unit,
            Map<String, Set<String>> repoTypesBySimpleName,
            Set<String> allRepoFqns,
            Set<ExtractedRelationship> relationships
    ) {
        String cleanTarget = stripGenerics(rawTargetName);
        if (cleanTarget.isBlank() || sourceSymbol.equals(cleanTarget)) {
            return;
        }

        String resolvedFqn = resolveTypeFqn(cleanTarget, unit, repoTypesBySimpleName, allRepoFqns);
        if (sourceSymbol.equals(resolvedFqn)) {
            return;
        }

        relationships.add(new ExtractedRelationship(
                sourceSymbol,
                truncate(cleanTarget, 500),
                resolvedFqn != null ? truncate(resolvedFqn, 500) : null,
                relType,
                resolvedFqn != null ? ResolutionStatus.RESOLVED : ResolutionStatus.UNRESOLVED
        ));
    }

    private String resolveTypeFqn(
            String rawTypeName,
            ParsedUnit unit,
            Map<String, Set<String>> repoTypesBySimpleName,
            Set<String> allRepoFqns
    ) {
        if (rawTypeName == null || rawTypeName.isBlank()) {
            return null;
        }
        if (rawTypeName.contains(".")) {
            return allRepoFqns.contains(rawTypeName) ? rawTypeName : rawTypeName;
        }

        // 1. Explicit import
        String imported = unit.explicitImports().get(rawTypeName);
        if (imported != null) {
            return imported;
        }

        // 2. Same package inside repository
        String samePkgCandidate = unit.packageName().isEmpty()
                ? rawTypeName
                : unit.packageName() + "." + rawTypeName;
        if (unit.localDeclaredFqns().contains(samePkgCandidate) || allRepoFqns.contains(samePkgCandidate)) {
            return samePkgCandidate;
        }

        // 3. Wildcard import matching known repo type
        for (String wildcardPkg : unit.wildcardImports()) {
            String candidate = wildcardPkg + "." + rawTypeName;
            if (allRepoFqns.contains(candidate)) {
                return candidate;
            }
        }

        // 4. Unique type inside repository by simple name if unambiguously in same file
        for (String localFqn : unit.localDeclaredFqns()) {
            if (simpleNameOf(localFqn).equals(rawTypeName)) {
                return localFqn;
            }
        }

        return null;
    }

    private static SymbolType resolveSymbolType(TypeDeclaration<?> type) {
        if (type instanceof ClassOrInterfaceDeclaration cid) {
            return cid.isInterface() ? SymbolType.INTERFACE : SymbolType.CLASS;
        }
        if (type instanceof EnumDeclaration) {
            return SymbolType.ENUM;
        }
        if (type instanceof RecordDeclaration) {
            return SymbolType.RECORD;
        }
        if (type instanceof AnnotationDeclaration) {
            return SymbolType.ANNOTATION_TYPE;
        }
        return SymbolType.CLASS;
    }

    private static String extractTypeParametersSummary(TypeDeclaration<?> type) {
        if (type instanceof ClassOrInterfaceDeclaration cid && !cid.getTypeParameters().isEmpty()) {
            return cid.getTypeParameters().stream()
                    .map(Node::toString)
                    .collect(Collectors.joining(", ", "<", ">"));
        }
        if (type instanceof RecordDeclaration rd && !rd.getTypeParameters().isEmpty()) {
            return rd.getTypeParameters().stream()
                    .map(Node::toString)
                    .collect(Collectors.joining(", ", "<", ">"));
        }
        return null;
    }

    private static String formatModifiers(List<Modifier> modifiers) {
        if (modifiers == null || modifiers.isEmpty()) {
            return "";
        }
        return modifiers.stream()
                .map(m -> m.getKeyword().asString())
                .collect(Collectors.joining(" "));
    }

    private static String formatParameters(List<Parameter> parameters) {
        if (parameters == null || parameters.isEmpty()) {
            return "";
        }
        return parameters.stream()
                .map(p -> p.getTypeAsString() + " " + p.getNameAsString())
                .collect(Collectors.joining(", "));
    }

    private static AnnotationSummary summarizeAnnotations(List<AnnotationExpr> annotations) {
        if (annotations == null || annotations.isEmpty()) {
            return new AnnotationSummary(null, null);
        }
        List<String> all = new ArrayList<>();
        List<String> spring = new ArrayList<>();
        for (AnnotationExpr ann : annotations) {
            String formatted = ann.toString();
            all.add(formatted);
            String simpleName = simpleNameOf(ann.getNameAsString());
            if (SPRING_ANNOTATIONS.contains(simpleName)) {
                spring.add(formatted);
            }
        }
        return new AnnotationSummary(
                truncate(String.join(", ", all), 4000),
                spring.isEmpty() ? null : truncate(String.join(", ", spring), 2000)
        );
    }

    private record AnnotationSummary(String all, String springOnly) {
    }

    private static AnalyzedFileResult failedFile(RepositoryFile file, int lineCount, String error) {
        return new AnalyzedFileResult(
                file.getId(),
                file.getFilePath(),
                file.getFileName(),
                null,
                lineCount,
                0, 0, 0, 0, 0, 0, 0,
                null,
                ParsingStatus.FAILED,
                error,
                List.of()
        );
    }

    private static int startLine(Node node) {
        return node.getBegin().map(p -> p.line).orElse(0);
    }

    private static int endLine(Node node) {
        return node.getEnd().map(p -> p.line).orElse(0);
    }

    private static int countLines(String content) {
        if (content == null || content.isEmpty()) return 0;
        return content.split("\r?\n", -1).length;
    }

    private static String stripGenerics(String typeName) {
        if (typeName == null) return "";
        int idx = typeName.indexOf('<');
        String base = idx >= 0 ? typeName.substring(0, idx) : typeName;
        return base.replace("[]", "").trim();
    }

    private static String simpleNameOf(String name) {
        if (name == null) return "";
        int idx = name.lastIndexOf('.');
        return idx >= 0 ? name.substring(idx + 1) : name;
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) return null;
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }

    private static final class Counters {
        int classes;
        int interfaces;
        int enums;
        int records;
        int methods;
        int constructors;
        int fields;
    }
}

