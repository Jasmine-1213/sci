package com.example.cia.parser.engine;

import com.example.cia.parser.config.ParsingOptions;
import com.example.cia.parser.engine.AnnotationInterpreter;
import com.example.cia.parser.engine.MethodCallAnalyzer;
import com.example.cia.parser.engine.context.ClassContext;
import com.example.cia.parser.engine.context.FieldContext;
import com.example.cia.parser.engine.context.MethodContext;
import com.example.cia.parser.engine.interpreter.SpringHttpAnnotationInterpreter;
import com.example.cia.parser.exception.ParserException;
import com.example.cia.parser.model.CallType;
import com.example.cia.parser.model.HttpServiceEndpoint;
import com.example.cia.parser.model.JavaSourceSummary;
import com.example.cia.parser.model.MethodCall;
import com.example.cia.parser.model.ParsedAnnotation;
import com.example.cia.parser.model.ParsedClass;
import com.example.cia.parser.model.ParsedField;
import com.example.cia.parser.model.ParsedMethod;
import com.example.cia.parser.model.ParsedParameter;
import com.example.cia.parser.model.ParsedSqlStatement;
import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.ArrayInitializerExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.MemberValuePair;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.NormalAnnotationExpr;
import com.github.javaparser.ast.expr.SingleMemberAnnotationExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.nodeTypes.NodeWithModifiers;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.resolution.UnsolvedSymbolException;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.types.ResolvedType;
import com.github.javaparser.ast.ImportDeclaration;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.LongLiteralExpr;
import com.github.javaparser.ast.expr.DoubleLiteralExpr;
import com.github.javaparser.ast.expr.BooleanLiteralExpr;
import com.github.javaparser.ast.expr.CharLiteralExpr;
import com.github.javaparser.ast.expr.NullLiteralExpr;
import com.github.javaparser.ast.expr.ThisExpr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Compilation unit processor: single parse, extract structure + annotations, run
 * interpreters and analyzers.
 */
public final class AstWalker {

    private static final Logger LOGGER = LoggerFactory.getLogger(AstWalker.class);

    private final List<AnnotationInterpreter> interpreters = new ArrayList<>();
    private final List<MethodCallAnalyzer> analyzers = new ArrayList<>();

    public AstWalker() {
        // default: Spring HTTP interpreter
        this.interpreters.add(new SpringHttpAnnotationInterpreter());
        // method call analyzers (JdbcTemplate, MyBatis-Plus)
        this.analyzers.add(new com.example.cia.parser.engine.analyzer.JdbcTemplateCallAnalyzer());
        this.analyzers.add(new com.example.cia.parser.engine.analyzer.MyBatisPlusCallAnalyzer());
    }

    public JavaSourceSummary processFile(final JavaParser javaParser,
            final Path sourceFile,
            final ParsingOptions options,
            final PluginSinks sinks) {
        final ParseResult<CompilationUnit> pr;
        try {
            pr = javaParser.parse(sourceFile);
        } catch (IOException e) {
            LOGGER.error("Failed to read Java file: {}", sourceFile, e);
            throw new ParserException("Failed to read Java file " + sourceFile, e);
        }
        if (!pr.getResult().isPresent()) {
            return new JavaSourceSummary(Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
        }
        final CompilationUnit cu = pr.getResult().get();

        final List<ParsedClass> classes = new ArrayList<>();
        final List<HttpServiceEndpoint> localHttp = new ArrayList<>();
        final List<ParsedSqlStatement> localSql = new ArrayList<>();

        final PluginSinks fileSinks = new PluginSinks() {
            @Override
            public void emitSql(final ParsedSqlStatement stmt) {
                if (stmt != null)
                    localSql.add(stmt);
                if (stmt != null)
                    sinks.emitSql(stmt);
            }

            @Override
            public void emitHttp(final HttpServiceEndpoint endpoint) {
                if (endpoint != null)
                    localHttp.add(endpoint);
                if (endpoint != null)
                    sinks.emitHttp(endpoint);
            }
        };

        final String pkg = cu.getPackageDeclaration().map(pd -> pd.getNameAsString()).orElse("");

        for (final ClassOrInterfaceDeclaration cls : cu.findAll(ClassOrInterfaceDeclaration.class)) {
            final String clsName = cls.getNameAsString();
            final String classFqn = pkg.isEmpty() ? clsName : (pkg + "." + clsName);
            final ParsedClass.Builder cb = new ParsedClass.Builder()
                    .packageName(pkg)
                    .fullyQualifiedName(classFqn)
                    .interfaceType(cls.isInterface())
                    .modifiers(toModifierList(cls));

            // class annotations
            for (final AnnotationExpr annExpr : cls.getAnnotations()) {
                final ParsedAnnotation pa = toParsedAnnotation(annExpr);
                cb.addAnnotation(pa);
                final ClassContext cctx = new ClassContext(cu, cls, classFqn, options, javaParser);
                for (final AnnotationInterpreter it : interpreters) {
                    it.onClassAnnotation(cctx, pa, fileSinks);
                }
            }

            // fields
            for (final FieldDeclaration fd : cls.getFields()) {
                final List<String> fieldModifiers = toModifierList(fd);
                for (final VariableDeclarator var : fd.getVariables()) {
                    final ParsedField.Builder fb = new ParsedField.Builder()
                            .name(var.getNameAsString())
                            .declaringClass(classFqn)
                            .typeFqn(describeType(fd.getElementType()))
                            .modifiers(fieldModifiers)
                            .aliasName(null); // TODO
                    for (final AnnotationExpr fa : fd.getAnnotations()) {
                        final ParsedAnnotation pfa = toParsedAnnotation(fa);
                        fb.addAnnotation(pfa);
                        final FieldContext fctx = new FieldContext(cu, cls, fd, classFqn, options, javaParser);
                        for (final AnnotationInterpreter it : interpreters) {
                            it.onFieldAnnotation(fctx, pfa, fileSinks);
                        }
                    }
                    cb.addField(fb.build());
                }
            }

            // methods
            for (final MethodDeclaration md : cls.getMethods()) {
                final String methodFqn = com.example.cia.parser.util.FqnNormalizer.buildMethodFqn(classFqn, md, this::describeType);
                final ParsedMethod.Builder mb = new ParsedMethod.Builder()
                        .methodFqn(com.example.cia.parser.util.FqnNormalizer.normalizeMethodFqn(methodFqn))
                        .name(md.getNameAsString())
                        .declaringClass(classFqn)
                        .signature(md.getSignature().asString())
                        .returnType(describeType(md.getType()))
                        .modifiers(toModifierList(md))
                        .startLine(md.getBegin().map(p -> p.line).orElse(-1))
                        .endLine(md.getEnd().map(p -> p.line).orElse(-1));

                final NodeList<Parameter> params = md.getParameters();
                for (int i = 0; i < params.size(); i++) {
                    final Parameter p = params.get(i);
                    mb.addParameter(new ParsedParameter.Builder()
                            .name(p.getNameAsString())
                            .methodFqn(methodFqn)
                            .typeFqn(describeType(p.getType()))
                            .position(i)
                            .modifiers(toModifierList(p))
                            .build());
                }

                // method annotations + interpret
                final MethodContext mctx = new MethodContext(cu, cls, md, classFqn, methodFqn, options, javaParser);
                for (final AnnotationExpr ma : md.getAnnotations()) {
                    final ParsedAnnotation pma = toParsedAnnotation(ma);
                    mb.addAnnotation(pma);
                    for (final AnnotationInterpreter it : interpreters) {
                        it.onMethodAnnotation(mctx, pma, fileSinks);
                    }
                }

                // method call scan -> analyzers + call graph
                final String normCaller = com.example.cia.parser.util.FqnNormalizer.normalizeMethodFqn(methodFqn);
                for (final MethodCallExpr call : md.findAll(MethodCallExpr.class)) {
                    // analyzers
                    for (final MethodCallAnalyzer az : analyzers) {
                        try {
                            if (az.supports(mctx, call)) {
                                az.analyze(mctx, call, fileSinks);
                            }
                        } catch (RuntimeException ex) {
                            LOGGER.debug("Analyzer failure on call {}: {}", call, ex.toString());
                        }
                    }
                    // outgoing call edge
                    final int line = call.getBegin().map(p -> p.line).orElse(-1);
                    final Optional<String> resolved = resolveTargetMethod(call);
                    if (resolved.isPresent()) {
                        mb.addOutgoingCall(new MethodCall(
                                normCaller,
                                com.example.cia.parser.util.FqnNormalizer.normalizeMethodFqn(resolved.get()),
                                CallType.SOURCE,
                                line));
                    } else {
                        final Optional<String> ht = buildHeuristicTarget(cu, cls, md, call); //TODO HEURISTIC necessary?
                        final String targetLike = ht.orElse(call.getNameAsString());
                        final CallType ct = ht.isPresent() ? CallType.HEURISTIC : CallType.SOURCE;
                        mb.addOutgoingCall(new MethodCall(
                                normCaller,
                                com.example.cia.parser.util.FqnNormalizer.normalizeMethodFqn(targetLike),
                                ct,
                                line));
                    }
                }

                cb.addMethod(mb.build());
            }

            classes.add(cb.build());
        }

        return new JavaSourceSummary(classes, localHttp, localSql);
    }

    private List<String> toModifierList(final NodeWithModifiers<?> node) {
        final List<String> modifiers = new ArrayList<>();
        node.getModifiers().forEach(m -> modifiers.add(m.getKeyword().asString()));
        return modifiers;
    }

    private ParsedAnnotation toParsedAnnotation(final AnnotationExpr ann) {
        final ParsedAnnotation.Builder b = new ParsedAnnotation.Builder();
        b.name(simpleName(ann));
        try {
            final String qn = ann.resolve().getQualifiedName();
            b.qualifiedName(qn);
        } catch (Throwable ignore) {
        }
        b.lineNumber(ann.getBegin().map(p -> Integer.valueOf(p.line)).orElse(null));
        if (ann instanceof SingleMemberAnnotationExpr) {
            final SingleMemberAnnotationExpr s = (SingleMemberAnnotationExpr) ann;
            b.attribute("value", extractAttributeValues(s.getMemberValue()));
        } else if (ann instanceof NormalAnnotationExpr) {
            final NormalAnnotationExpr n = (NormalAnnotationExpr) ann;
            for (final MemberValuePair pair : n.getPairs()) {
                b.attribute(pair.getNameAsString(), extractAttributeValues(pair.getValue()));
            }
        }
        return b.build();
    }

    private List<String> extractAttributeValues(final Expression expr) {
        final List<String> values = new ArrayList<>();
        if (expr == null)
            return values;
        if (expr instanceof StringLiteralExpr) {
            values.add(((StringLiteralExpr) expr).asString());
        } else if (expr instanceof ArrayInitializerExpr) {
            ((ArrayInitializerExpr) expr).getValues().forEach(v -> values.addAll(extractAttributeValues(v)));
        } else if (expr instanceof NameExpr) {
            values.add(((NameExpr) expr).getNameAsString());
        } else if (expr instanceof FieldAccessExpr) {
            values.add(((FieldAccessExpr) expr).getNameAsString());
        } else {
            values.add(expr.toString());
        }
        return values;
    }

    private String simpleName(final AnnotationExpr annotation) {
        final String name = annotation.getNameAsString();
        final int lastDot = name.lastIndexOf('.');
        return lastDot < 0 ? name : name.substring(lastDot + 1);
    }

    private String describeType(final Type type) {
        try {
            final ResolvedType rt = type.resolve();
            return rt.describe();
        } catch (UnsolvedSymbolException | UnsupportedOperationException ex) {
            return type.asString();
        }
    }

    private Optional<String> resolveTargetMethod(final MethodCallExpr callExpr) {
        try {
            final ResolvedMethodDeclaration resolvedMethod = callExpr.resolve();
            final String qualified = resolvedMethod.getQualifiedSignature();
            return Optional.of(normalizeQualifiedSignatureToHashStyle(qualified));
        } catch (final RuntimeException ex) {
            return Optional.empty();
        }
    }

    private String normalizeQualifiedSignatureToHashStyle(final String qualifiedSignature) {
        if (qualifiedSignature == null || qualifiedSignature.isEmpty()) {
            return qualifiedSignature;
        }
        final int lp = qualifiedSignature.indexOf('(');
        final int searchUntil = lp >= 0 ? lp : qualifiedSignature.length();
        final int lastDot = qualifiedSignature.lastIndexOf('.', searchUntil);
        if (lastDot < 0) {
            return qualifiedSignature;
        }
        return qualifiedSignature.substring(0, lastDot) + '#' + qualifiedSignature.substring(lastDot + 1);
    }

    private Optional<String> buildHeuristicTarget(final MethodCallExpr callExpr) {
        return callExpr.getScope().flatMap(scope -> {
            final Optional<String> qualifierType = resolveQualifierType(scope);
            if (!qualifierType.isPresent()) {
                return Optional.empty();
            }
            return Optional.of(buildHeuristicSignature(qualifierType.get(), callExpr));
        });
    }

    private Optional<String> resolveQualifierType(final Expression scope) {
        try {
            final ResolvedType resolvedType = scope.calculateResolvedType();
            final String described = describeResolvedType(resolvedType);
            return (described == null || described.isEmpty()) ? Optional.empty() : Optional.of(described);
        } catch (final RuntimeException ex) {
            return Optional.empty();
        }
    }

    private String buildHeuristicSignature(final String qualifierType, final MethodCallExpr callExpr) {
        final List<String> argumentTypes = new ArrayList<>();
        for (final Expression argument : callExpr.getArguments()) {
            argumentTypes.add(describeArgumentType(argument));
        }
        final String arguments = argumentTypes.isEmpty() ? "()" : "(" + String.join(",", argumentTypes) + ")";
        return qualifierType + "#" + callExpr.getNameAsString() + arguments;
    }

    private String describeArgumentType(final Expression argument) {
        try {
            final ResolvedType resolvedType = argument.calculateResolvedType();
            final String described = describeResolvedType(resolvedType);
            if (described != null && !described.isEmpty()) {
                return described;
            }
        } catch (final RuntimeException ex) {
        }
        if (argument instanceof StringLiteralExpr) {
            return "java.lang.String";
        }
        return "?";
    }

    private String describeResolvedType(final ResolvedType resolvedType) {
        try {
            if (resolvedType.isArray()) {
                final String component = describeResolvedType(resolvedType.asArrayType().getComponentType());
                return component.isEmpty() ? "" : component + "[]";
            }
            if (resolvedType.isReferenceType()) {
                return resolvedType.asReferenceType().getQualifiedName();
            }
            if (resolvedType.isPrimitive()) {
                return resolvedType.asPrimitive().describe();
            }
            if (resolvedType.isTypeVariable()) {
                return resolvedType.asTypeVariable().describe();
            }
            return resolvedType.describe();
        } catch (final RuntimeException ex) {
            try {
                return resolvedType.describe();
            } catch (final RuntimeException ignored) {
                return "";
            }
        }
    }

    // Heuristic builder with AST-only fallbacks when symbol solver fails
    private Optional<String> buildHeuristicTarget(final CompilationUnit cu,
            final ClassOrInterfaceDeclaration cls,
            final MethodDeclaration md,
            final MethodCallExpr callExpr) {
        final Optional<Expression> scopeOpt = callExpr.getScope();
        if (scopeOpt.isPresent()) {
            final Expression scope = scopeOpt.get();
            final String currentPkg = cu.getPackageDeclaration().map(pd -> pd.getNameAsString()).orElse("");
            final Optional<String> qualifierType = resolveQualifierTypeWithAst(cu, cls, md, scope, currentPkg);
            if (qualifierType.isPresent() && !qualifierType.get().isEmpty()) {
                return Optional.of(buildHeuristicSignature(qualifierType.get(), callExpr, cu, cls, md));
            }
        }
        // No explicit scope or unresolved -> default to current class
        final String pkg = cu.getPackageDeclaration().map(pd -> pd.getNameAsString()).orElse("");
        final String className = cls.getNameAsString();
        final String fqn = pkg.isEmpty() ? className : (pkg + "." + className);
        return Optional.of(buildHeuristicSignature(fqn, callExpr, cu, cls, md));
    }

    private Optional<String> resolveQualifierTypeWithAst(final CompilationUnit cu,
            final ClassOrInterfaceDeclaration cls,
            final MethodDeclaration md,
            final Expression scope,
            final String currentPkg) {
        try {
            final ResolvedType resolvedType = scope.calculateResolvedType();
            final String described = describeResolvedType(resolvedType);
            if (described != null && !described.isEmpty()) {
                return Optional.of(described);
            }
        } catch (final RuntimeException ex) {
            // ignore
        }
        if (scope instanceof NameExpr) {
            final String name = ((NameExpr) scope).getNameAsString();
            final String t = findDeclaredTypeByName(cu, cls, md, name, currentPkg);
            return (t == null || t.isEmpty()) ? Optional.empty() : Optional.of(t);
        }
        if (scope instanceof ThisExpr) {
            final String className = cls.getNameAsString();
            final String fqn = currentPkg.isEmpty() ? className : (currentPkg + "." + className);
            return Optional.of(fqn);
        }
        if (scope instanceof FieldAccessExpr) {
            final String simple = ((FieldAccessExpr) scope).getNameAsString();
            final String qualified = qualifyTypeName(cu, currentPkg, simple);
            return Optional.of(qualified);
        }
        return Optional.empty();
    }

    private String buildHeuristicSignature(final String qualifierType,
            final MethodCallExpr callExpr,
            final CompilationUnit cu,
            final ClassOrInterfaceDeclaration cls,
            final MethodDeclaration md) {
        final List<String> argumentTypes = new ArrayList<>();
        final String currentPkg = cu.getPackageDeclaration().map(pd -> pd.getNameAsString()).orElse("");
        for (final Expression argument : callExpr.getArguments()) {
            argumentTypes.add(describeArgumentType(argument, cu, cls, md, currentPkg));
        }
        final String arguments = argumentTypes.isEmpty() ? "()" : "(" + String.join(",", argumentTypes) + ")";
        return qualifierType + "#" + callExpr.getNameAsString() + arguments;
    }

    private String describeArgumentType(final Expression argument,
            final CompilationUnit cu,
            final ClassOrInterfaceDeclaration cls,
            final MethodDeclaration md,
            final String currentPkg) {
        try {
            final ResolvedType resolvedType = argument.calculateResolvedType();
            final String described = describeResolvedType(resolvedType);
            if (described != null && !described.isEmpty()) {
                return described;
            }
        } catch (final RuntimeException ex) {
            // ignore
        }
        if (argument instanceof NameExpr) {
            final String name = ((NameExpr) argument).getNameAsString();
            final String t = findDeclaredTypeByName(cu, cls, md, name, currentPkg);
            if (t != null && !t.isEmpty()) {
                return t;
            }
        }
        if (argument instanceof StringLiteralExpr)
            return "java.lang.String";
        if (argument instanceof IntegerLiteralExpr)
            return "int";
        if (argument instanceof LongLiteralExpr)
            return "long";
        if (argument instanceof DoubleLiteralExpr)
            return "double";
        if (argument instanceof BooleanLiteralExpr)
            return "boolean";
        if (argument instanceof CharLiteralExpr)
            return "char";
        if (argument instanceof NullLiteralExpr)
            return "?";
        return "?";
    }

    private String findDeclaredTypeByName(final CompilationUnit cu,
            final ClassOrInterfaceDeclaration cls,
            final MethodDeclaration md,
            final String name,
            final String currentPkg) {
        // parameters
        for (final Parameter p : md.getParameters()) {
            if (p.getNameAsString().equals(name)) {
                return qualifyTypeName(cu, currentPkg, describeType(p.getType()));
            }
        }
        // local variables
        for (final VariableDeclarator vd : md.findAll(VariableDeclarator.class)) {
            if (vd.getNameAsString().equals(name)) {
                return qualifyTypeName(cu, currentPkg, describeType(vd.getType()));
            }
        }
        // fields
        for (final FieldDeclaration fd : cls.getFields()) {
            for (final VariableDeclarator var : fd.getVariables()) {
                if (var.getNameAsString().equals(name)) {
                    return qualifyTypeName(cu, currentPkg, describeType(fd.getElementType()));
                }
            }
        }
        return null;
    }

    private String qualifyTypeName(final CompilationUnit cu,
            final String currentPkg,
            final String typeNameRaw) {
        if (typeNameRaw == null || typeNameRaw.isEmpty())
            return typeNameRaw;
        final String typeName = eraseGenerics(typeNameRaw);
        if (typeName.contains("."))
            return typeName;
        for (final ImportDeclaration id : cu.getImports()) {
            if (!id.isAsterisk()) {
                final String qn = id.getNameAsString();
                final int lastDot = qn.lastIndexOf('.');
                if (lastDot >= 0) {
                    final String simple = qn.substring(lastDot + 1);
                    if (simple.equals(typeName)) {
                        return qn;
                    }
                }
            }
        }
        switch (typeName) {
            case "String":
                return "java.lang.String";
            case "Integer":
                return "java.lang.Integer";
            case "Long":
                return "java.lang.Long";
            case "Double":
                return "java.lang.Double";
            case "Float":
                return "java.lang.Float";
            case "Short":
                return "java.lang.Short";
            case "Character":
                return "java.lang.Character";
            case "Boolean":
                return "java.lang.Boolean";
            case "Object":
                return "java.lang.Object";
            default:
                break;
        }
        return (currentPkg == null || currentPkg.isEmpty()) ? typeName : (currentPkg + "." + typeName);
    }

    private String eraseGenerics(final String typeName) {
        if (typeName == null)
            return null;
        final int lt = typeName.indexOf('<');
        return (lt >= 0) ? typeName.substring(0, lt).trim() : typeName.trim();
    }
}



