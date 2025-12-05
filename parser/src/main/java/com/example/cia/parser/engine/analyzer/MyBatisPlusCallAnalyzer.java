package com.example.cia.parser.engine.analyzer;

import com.example.cia.parser.config.ParsingOptions;
import com.example.cia.parser.engine.MethodCallAnalyzer;
import com.example.cia.parser.engine.PluginSinks;
import com.example.cia.parser.engine.context.MethodContext;
import com.example.cia.parser.model.ParsedSqlColumnUse;
import com.example.cia.parser.model.ParsedSqlStatement;
import com.example.cia.parser.model.SqlColumnRole;
import com.example.cia.parser.model.SqlCrudType;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.SimpleName;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.resolution.UnsolvedSymbolException;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.types.ResolvedReferenceType;
import com.github.javaparser.resolution.types.ResolvedType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * MethodCallAnalyzer for MyBatis-Plus CRUD detection.
 * Simplified but effective: detects CRUD method names on Mapper/IService-like targets,
 * resolves entity generic argument or from wrapper/arguments, and emits a synthetic SQL statement
 * with table name (from @TableName or camel_to_snake of simple class name).
 */
public final class MyBatisPlusCallAnalyzer implements MethodCallAnalyzer {

    private static final Map<String, SqlCrudType> MP_METHOD_CRUD = createCrudMap();
    private static Map<String, SqlCrudType> createCrudMap() {
        final Map<String, SqlCrudType> m = new HashMap<>();
        // BaseMapper
        m.put("insert", SqlCrudType.CREATE);
        m.put("deleteById", SqlCrudType.DELETE);
        m.put("delete", SqlCrudType.DELETE);
        m.put("deleteBatchIds", SqlCrudType.DELETE);
        m.put("deleteByMap", SqlCrudType.DELETE);
        m.put("updateById", SqlCrudType.UPDATE);
        m.put("update", SqlCrudType.UPDATE);
        m.put("selectById", SqlCrudType.READ);
        m.put("selectBatchIds", SqlCrudType.READ);
        m.put("selectByMap", SqlCrudType.READ);
        m.put("selectOne", SqlCrudType.READ);
        m.put("selectCount", SqlCrudType.READ);
        m.put("selectList", SqlCrudType.READ);
        m.put("selectMaps", SqlCrudType.READ);
        m.put("selectObjs", SqlCrudType.READ);
        m.put("selectPage", SqlCrudType.READ);
        m.put("selectMapsPage", SqlCrudType.READ);
        // IService
        m.put("save", SqlCrudType.CREATE);
        m.put("saveBatch", SqlCrudType.CREATE);
        m.put("saveOrUpdate", SqlCrudType.UPDATE);
        m.put("updateBatchById", SqlCrudType.UPDATE);
        m.put("removeById", SqlCrudType.DELETE);
        m.put("remove", SqlCrudType.DELETE);
        m.put("removeByIds", SqlCrudType.DELETE);
        m.put("removeByMap", SqlCrudType.DELETE);
        m.put("getById", SqlCrudType.READ);
        m.put("getOne", SqlCrudType.READ);
        m.put("list", SqlCrudType.READ);
        m.put("listByIds", SqlCrudType.READ);
        m.put("page", SqlCrudType.READ);
        return m;
    }

    private final Map<String, EntityMapping> mappingCache = new HashMap<>();

        @Override
    public boolean supports(final MethodContext ctx, final MethodCallExpr call) {
        final String n = call.getNameAsString();
        if (!MP_METHOD_CRUD.containsKey(n)) return false;
        final Optional<Expression> scope = call.getScope();
        if (!scope.isPresent()) return false;
        if (isMpMapperOrService(scope.get())) return true;
        try {
            final com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration rmd = call.resolve();
            final String ownerQn = rmd == null ? null : rmd.declaringType().getQualifiedName();
            if (ownerQn != null && ownerQn.startsWith("com.baomidou.mybatisplus")) return true;
        } catch (RuntimeException ignore) {}
        return false;
    }
    @Override
    public void analyze(final MethodContext ctx, final MethodCallExpr call, final PluginSinks sinks) {
        final String methodName = call.getNameAsString();
        final SqlCrudType crud = MP_METHOD_CRUD.get(methodName);
        final Optional<Expression> scope = call.getScope();
        if (!scope.isPresent()) return;

        // resolve entity FQN
        String entityFqn = resolveEntityFqnFromScope(scope.get()).orElse(null);
        if (entityFqn == null) {
            entityFqn = resolveEntityFqnFromWrapperArg(call).orElse(null);
        }
        if (entityFqn == null) {
            entityFqn = resolveEntityFqnFromArgs(call).orElse(null);
        }
        if (entityFqn == null || entityFqn.trim().isEmpty()) return;

                final EntityMapping mapping = resolveEntityMapping(entityFqn, ctx.getOptions(), ctx.getJavaParser());
        // Avoid over-guessing: only emit when table is positively resolved (e.g., via @TableName)
        // and entity type is not an unresolved generic fallback.
        if (mapping.tableName == null || mapping.tableName.trim().isEmpty()) return;
        if ("java.lang.Object".equals(mapping.entityFqn)) return;
        final String tableName = mapping.tableName;

        // columns and roles (best-effort): derive from entity mapping
        final List<ParsedSqlColumnUse> cols = new ArrayList<>();
        final java.util.Set<String> allColumns = new java.util.LinkedHashSet<>();
        allColumns.addAll(mapping.fieldToColumn.values());
        allColumns.addAll(mapping.idColumns);
        if (crud == SqlCrudType.CREATE) {
            for (final String c : allColumns) {
                if (!mapping.idColumns.contains(c)) {
                    cols.add(new ParsedSqlColumnUse(tableName, c, SqlColumnRole.INSERT));
                }
            }
        } else if (crud == SqlCrudType.UPDATE) {
            for (final String c : allColumns) {
                if (mapping.idColumns.contains(c)) {
                    cols.add(new ParsedSqlColumnUse(tableName, c, SqlColumnRole.WHERE));
                } else {
                    cols.add(new ParsedSqlColumnUse(tableName, c, SqlColumnRole.UPDATE));
                }
            }
        } else if (crud == SqlCrudType.DELETE) {
            for (final String idc : mapping.idColumns) {
                cols.add(new ParsedSqlColumnUse(tableName, idc, SqlColumnRole.WHERE));
            }
        } else if (crud == SqlCrudType.READ) {
            for (final String c : allColumns) {
                cols.add(new ParsedSqlColumnUse(tableName, c, SqlColumnRole.SELECT));
            }
        }

        final MethodDeclaration md = ctx.getMethodDecl();
        final int line = call.getBegin().isPresent() ? call.getBegin().get().line : -1;
        final String identifier = "MP:" + md.getNameAsString() + (line > 0 ? ("#L" + line) : "");
        final String rawSql = "MYBATIS_PLUS " + crud.name() + " " + tableName + " via " + call.getNameAsString();

        final ParsedSqlStatement stmt = new ParsedSqlStatement.Builder()
                .identifier(identifier)
                .mapperNamespace(ctx.getClassFqn())
                .mapperId(md.getNameAsString())
                .rawSql(rawSql)
                .crudType(crud)
                .framework("MYBATIS_PLUS")
                .addTable(tableName)
                .columnUses(cols)
                .build();
        sinks.emitSql(stmt);
    }

    private Optional<String> resolveEntityFqnFromScope(final Expression scope) {
        try {
            final ResolvedType t = scope.calculateResolvedType();
            if (t != null && t.isReferenceType()) {
                final ResolvedReferenceType rt = t.asReferenceType();
                final String e = extractFirstTypeArg(rt);
                if (e != null) return Optional.of(e);
                for (final ResolvedReferenceType anc : rt.getAllAncestors()) {
                    final String ee = extractFirstTypeArg(anc);
                    if (ee != null) return Optional.of(ee);
                }
            }
        } catch (RuntimeException ignore) {}
        return Optional.empty();
    }

    private Optional<String> resolveEntityFqnFromWrapperArg(final MethodCallExpr call) {
        for (final Expression a : call.getArguments()) {
            try {
                final ResolvedType t = a.calculateResolvedType();
                if (t != null && t.isReferenceType()) {
                    final ResolvedReferenceType rt = t.asReferenceType();
                    final String qn = rt.getQualifiedName();
                    if (qn != null && qn.toLowerCase(Locale.ENGLISH).contains("wrapper")) {
                        final String e = extractFirstTypeArg(rt);
                        if (e != null) return Optional.of(e);
                    }
                }
            } catch (RuntimeException ignore) {}
        }
        return Optional.empty();
    }

    private Optional<String> resolveEntityFqnFromArgs(final MethodCallExpr call) {
        for (final Expression a : call.getArguments()) {
            try {
                final ResolvedType t = a.calculateResolvedType();
                if (t != null && t.isReferenceType()) {
                    final ResolvedReferenceType rt = t.asReferenceType();
                    final String qn = rt.getQualifiedName();
                    if (qn != null && !qn.toLowerCase(Locale.ENGLISH).contains("wrapper")) {
                        return Optional.of(qn);
                    }
                }
            } catch (RuntimeException ignore) {}
        }
        return Optional.empty();
    }

    private boolean isMpMapperOrService(final Expression scope) {
        try {
            final ResolvedType t = scope.calculateResolvedType();
            if (t != null && t.isReferenceType()) {
                final ResolvedReferenceType rt = t.asReferenceType();
                if (isMpMapperOrService(rt)) return true;
                for (final ResolvedReferenceType anc : rt.getAllAncestors()) {
                    if (isMpMapperOrService(anc)) return true;
                }
            }
        } catch (RuntimeException ignore) {}
        return false;
    }

    private boolean isMpMapperOrService(final ResolvedReferenceType rt) {
        if (rt == null) return false;
        final String qn = rt.getQualifiedName();
        return "com.baomidou.mybatisplus.core.mapper.BaseMapper".equals(qn)
                || "com.baomidou.mybatisplus.extension.service.IService".equals(qn);
    }

    private String extractFirstTypeArg(final ResolvedReferenceType rt) {
        try {
            final List<ResolvedType> tas = rt.typeParametersValues();
            if (tas != null && !tas.isEmpty()) {
                final ResolvedType e = tas.get(0);
                if (e.isReferenceType()) return e.asReferenceType().getQualifiedName();
                return e.describe();
            }
        } catch (RuntimeException ignore) {}
        return null;
    }

    private EntityMapping resolveEntityMapping(final String entityFqn, final ParsingOptions options,
                                               final com.github.javaparser.JavaParser javaParser) {
        EntityMapping cached = mappingCache.get(entityFqn);
        if (cached != null) return cached;
        final EntityMapping mapping = new EntityMapping();
        mapping.entityFqn = entityFqn;
        mapping.tableName = null;
        // try read source for @TableName and @TableId/@TableField (best-effort)
        final Path source = options.getSourceRoot().resolve(entityFqn.replace('.', '/') + ".java");
        if (Files.isRegularFile(source)) {
            try {
                final com.github.javaparser.ParseResult<com.github.javaparser.ast.CompilationUnit> pr = javaParser.parse(source);
                if (pr.getResult().isPresent()) {
                    final com.github.javaparser.ast.CompilationUnit cu = pr.getResult().get();
                    final Optional<com.github.javaparser.ast.body.ClassOrInterfaceDeclaration> clsOpt = cu.findFirst(com.github.javaparser.ast.body.ClassOrInterfaceDeclaration.class);
                    if (clsOpt.isPresent()) {
                        final com.github.javaparser.ast.body.ClassOrInterfaceDeclaration cls = clsOpt.get();
                        cls.getAnnotations().forEach(a -> {
                            final String an = a.getNameAsString();
                            if (an.endsWith("TableName")) {
                                if (a instanceof com.github.javaparser.ast.expr.SingleMemberAnnotationExpr) {
                                    final Expression v = ((com.github.javaparser.ast.expr.SingleMemberAnnotationExpr) a).getMemberValue();
                                    if (v instanceof StringLiteralExpr) mapping.tableName = ((StringLiteralExpr) v).asString();
                                } else if (a instanceof com.github.javaparser.ast.expr.NormalAnnotationExpr) {
                                    for (final com.github.javaparser.ast.expr.MemberValuePair p : ((com.github.javaparser.ast.expr.NormalAnnotationExpr) a).getPairs()) {
                                        if ("value".equals(p.getNameAsString()) && p.getValue() instanceof StringLiteralExpr) {
                                            mapping.tableName = ((StringLiteralExpr) p.getValue()).asString();
                                        }
                                    }
                                }
                            }
                        });
                        cu.findAll(com.github.javaparser.ast.body.VariableDeclarator.class).forEach(var -> {
                            var.getParentNode().ifPresent(parent -> {
                                if (parent instanceof com.github.javaparser.ast.body.FieldDeclaration) {
                                    final com.github.javaparser.ast.body.FieldDeclaration fd = (com.github.javaparser.ast.body.FieldDeclaration) parent;
                                    fd.getAnnotations().forEach(a -> {
                                        final String an = a.getNameAsString();
                                        if (an.endsWith("TableField") || an.endsWith("TableId")) {
                                            String column = null;
                                            if (a instanceof com.github.javaparser.ast.expr.SingleMemberAnnotationExpr) {
                                                final Expression v = ((com.github.javaparser.ast.expr.SingleMemberAnnotationExpr) a).getMemberValue();
                                                if (v instanceof StringLiteralExpr) column = ((StringLiteralExpr) v).asString();
                                            } else if (a instanceof com.github.javaparser.ast.expr.NormalAnnotationExpr) {
                                                for (final com.github.javaparser.ast.expr.MemberValuePair p : ((com.github.javaparser.ast.expr.NormalAnnotationExpr) a).getPairs()) {
                                                    if ("value".equals(p.getNameAsString()) && p.getValue() instanceof StringLiteralExpr) {
                                                        column = ((StringLiteralExpr) p.getValue()).asString();
                                                    }
                                                }
                                            }
                                            if (column != null && !column.trim().isEmpty()) {
                                                mapping.fieldToColumn.put(var.getNameAsString(), column);
                                                if (an.endsWith("TableId")) mapping.idColumns.add(column);
                                            }
                                        }
                                    });
                                }
                            });
                        });
                    }
                }
            } catch (IOException ignore) {}
        }
        mappingCache.put(entityFqn, mapping);
        return mapping;
    }

    private String simpleName(final String fqn) {
        final int p = fqn == null ? -1 : fqn.lastIndexOf('.');
        return fqn == null ? "" : (p >= 0 ? fqn.substring(p + 1) : fqn);
    }

    private String camelToSnake(final String s) {
        if (s == null || s.isEmpty()) return s;
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if (Character.isUpperCase(c)) {
                if (i > 0) sb.append('_');
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static final class EntityMapping {
        String entityFqn;
        String tableName;
        final Map<String, String> fieldToColumn = new HashMap<>();
        final java.util.Set<String> idColumns = new java.util.LinkedHashSet<>();
    }
}
