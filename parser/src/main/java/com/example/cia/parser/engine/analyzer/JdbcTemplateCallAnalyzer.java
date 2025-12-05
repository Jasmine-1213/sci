package com.example.cia.parser.engine.analyzer;

import com.example.cia.parser.engine.MethodCallAnalyzer;
import com.example.cia.parser.engine.PluginSinks;
import com.example.cia.parser.engine.context.MethodContext;
import com.example.cia.parser.model.ParsedSqlColumnUse;
import com.example.cia.parser.model.ParsedSqlStatement;
import com.example.cia.parser.model.SqlColumnRole;
import com.example.cia.parser.model.SqlCrudType;
import com.example.cia.parser.service.SqlColumnUsageExtractor;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.expr.*;
import com.github.javaparser.resolution.types.ResolvedReferenceType;
import com.github.javaparser.resolution.types.ResolvedType;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.Statements;
import net.sf.jsqlparser.util.TablesNamesFinder;

import java.util.*;

/**
 * MethodCallAnalyzer for JdbcTemplate / NamedParameterJdbcTemplate SQL extraction.
 */
public final class JdbcTemplateCallAnalyzer implements MethodCallAnalyzer {

    private static final Set<String> SUPPORTED_METHODS = new HashSet<>(Arrays.asList(
            "query", "queryForObject", "queryForList", "queryForMap",
            "update", "batchUpdate", "execute"));

    private static final java.util.regex.Pattern NAMED_PARAM = java.util.regex.Pattern.compile(":[A-Za-z0-9_]+\b");

    private final SqlColumnUsageExtractor columnExtractor = new SqlColumnUsageExtractor();

    @Override
    public boolean supports(final MethodContext ctx, final MethodCallExpr call) {
        final String name = call.getNameAsString();
        if ("prepareStatement".equals(name)) return true;
        if (!SUPPORTED_METHODS.contains(name)) return false;
        final Optional<Expression> scope = call.getScope();
        return scope.isPresent() && isJdbcTemplateLike(scope.get());
    }

    @Override
    public void analyze(final MethodContext ctx, final MethodCallExpr call, final PluginSinks sinks) {
        final String name = call.getNameAsString();
        final Optional<Expression> scope = call.getScope();
        String rawSql = null;
        if ("prepareStatement".equals(name)) {
            if (!call.getArguments().isEmpty()) rawSql = tryResolveSql(call.getArgument(0), ctx.getMethodDecl(), call);
        } else if (SUPPORTED_METHODS.contains(name) && scope.isPresent() && isJdbcTemplateLike(scope.get())) {
            final Expression firstArg = call.getArguments().isEmpty() ? null : call.getArgument(0);
            rawSql = tryResolveSql(firstArg, ctx.getMethodDecl(), call);
            if (rawSql == null || rawSql.trim().isEmpty()) rawSql = findSqlInLambdaArgs(call);
        }
        if (rawSql == null || rawSql.trim().isEmpty()) return;
        rawSql = sanitizeNamedParam(rawSql);

        final String classFqn = ctx.getClassFqn();
        final MethodDeclaration md = ctx.getMethodDecl();
        final int line = call.getBegin().isPresent() ? call.getBegin().get().line : -1;
        final String identifier = (line > 0) ? (md.getNameAsString() + "#L" + line) : md.getNameAsString();
        final SqlCrudType crudType = crudTypeFromSql(rawSql);

        final ParsedSqlStatement.Builder builder = new ParsedSqlStatement.Builder()
                .identifier(identifier)
                .mapperNamespace(classFqn)
                .mapperId(md.getNameAsString())
                .rawSql(rawSql)
                .crudType(crudType)
                .framework("JDBC_TEMPLATE");

        try {
            final String __parseSql = rewriteDynWildcardForParser(rawSql);
            final Statements statements = CCJSqlParserUtil.parseStatements(
                    __parseSql.endsWith(";") ? __parseSql : (__parseSql + ";"));
            final TablesNamesFinder finder = new TablesNamesFinder();
            for (final Statement st : statements.getStatements()) {
                for (final String t : finder.getTableList(st)) {
                    builder.addTable(restoreDynWildcard(t));
                }
                for (final ParsedSqlColumnUse use : columnExtractor.extractFromStatement(st)) {
                    builder.addColumnUse(restoreDynWildcard(use.getTable()), use.getColumn(), use.getRole());
                }
            }
        } catch (JSQLParserException e) {
            for (final String t : heuristicExtractTables(rawSql)) builder.addTable(restoreDynWildcard(t));
            for (final ParsedSqlColumnUse use : heuristicExtractColumns(rawSql, crudType)) {
                builder.addColumnUse(restoreDynWildcard(use.getTable()), use.getColumn(), use.getRole());
            }
        }

        sinks.emitSql(builder.build());
    }

    private boolean isJdbcTemplateLike(final Expression scope) {
        try {
            final ResolvedType t = scope.calculateResolvedType();
            if (t != null && t.isReferenceType()) {
                final ResolvedReferenceType rt = t.asReferenceType();
                if (isSpringJdbcTemplateOrOps(rt)) return true;
                for (final ResolvedReferenceType anc : rt.getAllAncestors()) {
                    if (isSpringJdbcTemplateOrOps(anc)) return true;
                }
            }
        } catch (RuntimeException ignore) {}
        final String s = scope.toString().toLowerCase(Locale.ENGLISH);
        return s.contains("jdbctemplate") || s.contains("jdbcoperations") || s.contains("namedparameterjdbctemplate");
    }

    private boolean isSpringJdbcTemplateOrOps(final ResolvedReferenceType rt) {
        if (rt == null) return false;
        final String qn = rt.getQualifiedName();
        return "org.springframework.jdbc.core.JdbcTemplate".equals(qn)
                || "org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate".equals(qn)
                || "org.springframework.jdbc.core.JdbcOperations".equals(qn)
                || "org.springframework.jdbc.core.namedparam.NamedParameterJdbcOperations".equals(qn);
    }

    private String tryResolveSql(final Expression expr, final MethodDeclaration md) {
        if (expr == null) return null;
        if (expr instanceof StringLiteralExpr) return ((StringLiteralExpr) expr).asString();
        if (expr instanceof TextBlockLiteralExpr) return ((TextBlockLiteralExpr) expr).getValue();
        if (expr instanceof BinaryExpr && ((BinaryExpr) expr).getOperator() == BinaryExpr.Operator.PLUS) {
            final String l = tryResolveSql(((BinaryExpr) expr).getLeft(), md);
            final String r = tryResolveSql(((BinaryExpr) expr).getRight(), md);
            if (l != null && r != null) return l + r;
        }
        return null;
    }

    private String tryResolveSql(final Expression expr, final MethodDeclaration md, final MethodCallExpr callSite) {
        if (expr == null) return null;
        if (expr instanceof StringLiteralExpr) return ((StringLiteralExpr) expr).asString();
        if (expr instanceof TextBlockLiteralExpr) return ((TextBlockLiteralExpr) expr).getValue();
        if (expr instanceof BinaryExpr && ((BinaryExpr) expr).getOperator() == BinaryExpr.Operator.PLUS) {
            final String l = tryResolveSql(((BinaryExpr) expr).getLeft(), md, callSite);
            final String r = tryResolveSql(((BinaryExpr) expr).getRight(), md, callSite);
            if (l != null && r != null) return l + r;
            if (l != null) return l + "*";
            if (r != null) return "*" + r;
            return null;
        }
        if (expr instanceof NameExpr) {
            final String var = ((NameExpr) expr).getNameAsString();
            final int callLine = callSite.getBegin().map(p -> p.line).orElse(Integer.MAX_VALUE);
            com.github.javaparser.ast.body.VariableDeclarator bestDecl = null;
            int bestDeclLine = -1;
            for (final com.github.javaparser.ast.body.VariableDeclarator vd : md.findAll(com.github.javaparser.ast.body.VariableDeclarator.class)) {
                if (!vd.getNameAsString().equals(var)) continue;
                final int line = vd.getBegin().map(p -> p.line).orElse(-1);
                if (line >= 0 && line <= callLine && line > bestDeclLine) { bestDecl = vd; bestDeclLine = line; }
            }
            String fromDecl = null;
            if (bestDecl != null && bestDecl.getInitializer().isPresent()) {
                fromDecl = tryResolveSql(bestDecl.getInitializer().get(), md, callSite);
            }
            com.github.javaparser.ast.expr.Expression fromAssignExpr = null;
            int bestAssignLine = -1;
            for (final com.github.javaparser.ast.expr.AssignExpr assign : md.findAll(com.github.javaparser.ast.expr.AssignExpr.class)) {
                if (!(assign.getTarget() instanceof NameExpr)) continue;
                final NameExpr t = (NameExpr) assign.getTarget();
                if (!t.getNameAsString().equals(var)) continue;
                final int line = assign.getBegin().map(p -> p.line).orElse(-1);
                if (line >= 0 && line <= callLine && line > bestAssignLine) { bestAssignLine = line; fromAssignExpr = assign.getValue(); }
            }
            String fromAssign = null;
            if (fromAssignExpr != null) {
                fromAssign = tryResolveSql(fromAssignExpr, md, callSite);
                if (fromAssign == null && fromAssignExpr instanceof MethodCallExpr) {
                    final MethodCallExpr mce = (MethodCallExpr) fromAssignExpr;
                    if ("toString".equals(mce.getNameAsString())) fromAssign = tryRebuildFromStringBuilder(mce, md, callLine);
                }
            }
            if (fromAssign != null) return fromAssign;
            if (fromDecl != null) return fromDecl;
            return "*";
        }
        if (expr instanceof MethodCallExpr) {
            final MethodCallExpr mce = (MethodCallExpr) expr;
            final String n = mce.getNameAsString();
            if ("toString".equals(n)) {
                final int callLine = callSite.getBegin().map(p -> p.line).orElse(Integer.MAX_VALUE);
                final String rebuilt = tryRebuildFromStringBuilder(mce, md, callLine);
                if (rebuilt != null) return rebuilt;
            }
            try {
                if ("format".equals(n) && mce.getScope().isPresent() && "String".equals(mce.getScope().get().toString())) {
                    if (!mce.getArguments().isEmpty() && mce.getArgument(0) instanceof StringLiteralExpr) {
                        String pattern = ((StringLiteralExpr) mce.getArgument(0)).asString();
                        pattern = pattern.replaceAll("%[0-9]*[a-zA-Z]", "*");
                        return pattern;
                    }
                }
            } catch (RuntimeException ignore) {}
        }
        if (expr instanceof ObjectCreationExpr) {
            final ObjectCreationExpr oce = (ObjectCreationExpr) expr;
            final String typeName = oce.getType().asString();
            if (typeName.endsWith("StringBuilder") || typeName.endsWith("StringBuffer")) {
                if (!oce.getArguments().isEmpty()) {
                    final Expression a0 = oce.getArgument(0);
                    final String init = tryResolveSql(a0, md, callSite);
                    return init == null ? "" : init;
                }
                return "";
            }
        }
        if (expr instanceof EnclosedExpr) return tryResolveSql(((EnclosedExpr) expr).getInner(), md, callSite);
        return null;
    }

    private String tryRebuildFromStringBuilder(final MethodCallExpr toStringCall, final MethodDeclaration md, final int untilLine) {
        if (!toStringCall.getScope().isPresent()) return null;
        Expression scope = toStringCall.getScope().get();
        String acc = null;
        while (scope instanceof MethodCallExpr) {
            final MethodCallExpr m = (MethodCallExpr) scope;
            if ("append".equals(m.getNameAsString())) {
                final Expression arg = m.getArguments().isEmpty() ? null : m.getArgument(0);
                final String part = tryResolveSql(arg, md, toStringCall);
                if (part != null) acc = (acc == null ? "" : acc) + part; else acc = (acc == null ? "" : acc) + "*";
                if (m.getScope().isPresent()) { scope = m.getScope().get(); continue; } else { break; }
            } else { break; }
        }
        if (scope instanceof ObjectCreationExpr) {
            final ObjectCreationExpr oce = (ObjectCreationExpr) scope;
            if (oce.getType().asString().endsWith("StringBuilder") || oce.getType().asString().endsWith("StringBuffer")) {
                String init = "";
                if (!oce.getArguments().isEmpty()) {
                    final Expression a0 = oce.getArgument(0);
                    final String s = tryResolveSql(a0, md, toStringCall);
                    init = (s == null ? "" : s);
                }
                return init + (acc == null ? "" : acc);
            }
        }
        if (scope instanceof NameExpr) {
            final String var = ((NameExpr) scope).getNameAsString();
            String init = ""; int declLine = -1;
            for (final com.github.javaparser.ast.body.VariableDeclarator vd : md.findAll(com.github.javaparser.ast.body.VariableDeclarator.class)) {
                if (!vd.getNameAsString().equals(var)) continue;
                final int line = vd.getBegin().map(p -> p.line).orElse(-1);
                if (line >= 0 && line <= untilLine && line > declLine) {
                    declLine = line;
                    if (vd.getInitializer().isPresent()) {
                        final Expression initExpr = vd.getInitializer().get();
                        if (initExpr instanceof ObjectCreationExpr) {
                            final ObjectCreationExpr oce = (ObjectCreationExpr) initExpr;
                            if (oce.getType().asString().endsWith("StringBuilder") || oce.getType().asString().endsWith("StringBuffer")) {
                                if (!oce.getArguments().isEmpty()) {
                                    final Expression a0 = oce.getArgument(0);
                                    final String s = tryResolveSql(a0, md, toStringCall);
                                    init = (s == null ? "" : s);
                                } else { init = ""; }
                            }
                        }
                    }
                }
            }
            final StringBuilder sb = new StringBuilder(init);
            for (final MethodCallExpr mc : md.findAll(MethodCallExpr.class)) {
                if (!mc.getBegin().isPresent()) continue;
                final int l = mc.getBegin().get().line;
                if (l <= declLine || l > untilLine) continue;
                if (!"append".equals(mc.getNameAsString())) continue;
                if (!mc.getScope().isPresent()) continue;
                final Expression sc = mc.getScope().get();
                if (sc instanceof NameExpr && ((NameExpr) sc).getNameAsString().equals(var)) {
                    final Expression arg = mc.getArguments().isEmpty() ? null : mc.getArgument(0);
                    final String part = tryResolveSql(arg, md, toStringCall);
                    sb.append(part == null ? "*" : part);
                }
            }
            return sb.toString();
        }
        return null;
    }

    private String findSqlInLambdaArgs(final MethodCallExpr call) {
        for (final Expression a : call.getArguments()) {
            if (a instanceof LambdaExpr) {
                final List<StringLiteralExpr> lits = ((LambdaExpr) a).findAll(StringLiteralExpr.class);
                if (!lits.isEmpty()) return lits.get(0).asString();
            }
            if (a instanceof ObjectCreationExpr) {
                final List<StringLiteralExpr> lits = ((ObjectCreationExpr) a).findAll(StringLiteralExpr.class);
                if (!lits.isEmpty()) return lits.get(0).asString();
            }
        }
        return null;
    }

    private String sanitizeNamedParam(final String sql) {
        if (sql == null) return null;
        return NAMED_PARAM.matcher(sql).replaceAll("?");
    }

    private SqlCrudType crudTypeFromSql(final String sql) {
        if (sql == null) return SqlCrudType.UNKNOWN;
        final String s = sql.trim().toLowerCase(Locale.ENGLISH);
        if (s.startsWith("select")) return SqlCrudType.READ;
        if (s.startsWith("insert")) return SqlCrudType.CREATE;
        if (s.startsWith("update")) return SqlCrudType.UPDATE;
        if (s.startsWith("delete")) return SqlCrudType.DELETE;
        return SqlCrudType.UNKNOWN;
    }

    private List<String> heuristicExtractTables(final String sql) {
        final List<String> tables = new ArrayList<>();
        if (sql == null) return tables;
        final String s = sql;
        final String[] regs = new String[] {
                "(?i)\\bFROM\\s+([A-Za-z0-9_`\\\"\\.\\*]+)",
                "(?i)\\bJOIN\\s+([A-Za-z0-9_`\\\"\\.\\*]+)",
                "(?i)\\bINSERT\\s+INTO\\s+([A-Za-z0-9_`\\\"\\.\\*]+)",
                "(?i)\\bUPDATE\\s+([A-Za-z0-9_`\\\"\\.\\*]+)",
                "(?i)\\bDELETE\\s+FROM\\s+([A-Za-z0-9_`\\\"\\.\\*]+)"
        };
        for (final String re : regs) {
            final java.util.regex.Pattern p = java.util.regex.Pattern.compile(re);
            final java.util.regex.Matcher m = p.matcher(s);
            while (m.find()) {
                final String ident = m.group(1);
                if (ident != null && !ident.trim().isEmpty()) tables.add(ident.trim());
            }
        }
        return tables;
    }

    // Heuristic extraction of columns when parser fails. Best-effort only.
    private List<ParsedSqlColumnUse> heuristicExtractColumns(final String sql, final SqlCrudType crudType) {
        final List<ParsedSqlColumnUse> cols = new ArrayList<>();
        if (sql == null || crudType == null) return cols;
        final String s = sql.replace('\n', ' ').replace('\r', ' ');
        try {
            switch (crudType) {
                case READ: {
                    final java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?is)^\\s*select\\s+(.*?)\\s+from\\b").matcher(s);
                    if (m.find()) {
                        final String list = m.group(1);
                        if (list != null && !list.trim().isEmpty() && !list.contains("*")) {
                            for (final String item : splitTopLevel(list, ',')) {
                                final String c = normalizeSelectItem(item);
                                if (!c.isEmpty()) cols.add(new ParsedSqlColumnUse(null, c, SqlColumnRole.SELECT));
                            }
                        }
                    }
                    break;
                }
                case CREATE: {
                    final java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?is)insert\\s+into\\s+[^\\(]+\\(([^)]*)\\)").matcher(s);
                    if (m.find()) {
                        final String list = m.group(1);
                        for (final String item : splitTopLevel(list, ',')) {
                            final String c = normalizeIdentifier(item);
                            if (!c.isEmpty()) cols.add(new ParsedSqlColumnUse(null, c, SqlColumnRole.INSERT));
                        }
                    }
                    break;
                }
                case UPDATE: {
                    final java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?is)update\\s+.+?\\s+set\\s+(.*?)(?:\\s+where\\b|$)").matcher(s);
                    if (m.find()) {
                        final String setPart = m.group(1);
                        for (final String assign : splitTopLevel(setPart, ',')) {
                            final int eq = assign.indexOf('=');
                            final String left = eq >= 0 ? assign.substring(0, eq) : assign;
                            final String c = normalizeIdentifier(left);
                            if (!c.isEmpty()) cols.add(new ParsedSqlColumnUse(null, c, SqlColumnRole.UPDATE));
                        }
                    }
                    break;
                }
                case DELETE:
                default:
                    break;
            }
        } catch (RuntimeException ignore) {}
        return cols;
    }

    private List<String> splitTopLevel(final String text, final char delimiter) {
        final List<String> parts = new ArrayList<>();
        if (text == null) return parts;
        int level = 0; int last = 0;
        for (int i = 0; i < text.length(); i++) {
            final char c = text.charAt(i);
            if (c == '(') level++; else if (c == ')' && level > 0) level--;
            else if (c == delimiter && level == 0) { parts.add(text.substring(last, i)); last = i + 1; }
        }
        if (last <= text.length()) parts.add(text.substring(last));
        final List<String> out = new ArrayList<>();
        for (final String p : parts) if (p != null) out.add(p.trim());
        return out;
    }

    private String normalizeSelectItem(final String item) {
        if (item == null) return "";
        String s = item.trim();
        s = s.replaceAll("(?i)^distinct\\s+", "");
        s = s.replaceAll("(?is)\\s+as\\s+[^\\s]+$", "");
        if (!s.contains("(") && s.indexOf(' ') > 0) s = s.substring(0, s.indexOf(' ')).trim();
        final int l = s.lastIndexOf('(');
        final int r = (l >= 0) ? s.indexOf(')', l + 1) : -1;
        if (l >= 0 && r > l) { final String inner = s.substring(l + 1, r); s = inner; }
        return normalizeIdentifier(s);
    }

    private String normalizeIdentifier(final String ident) {
        if (ident == null) return "";
        String s = ident.trim();
        if (s.isEmpty()) return "";
        s = s.replaceAll("(?is)\\s+as\\s+.*$", "");
        final int dot = s.lastIndexOf('.');
        if (dot >= 0) s = s.substring(dot + 1);
        if (s.startsWith("`") && s.endsWith("`") && s.length() >= 2) s = s.substring(1, s.length() - 1);
        if (s.startsWith("\"") && s.endsWith("\"") && s.length() >= 2) s = s.substring(1, s.length() - 1);
        return s.trim();
    }

    // 将表名中的 * 替换为 DYN（仅供解析），避免 JSQLParser 失败
    private String rewriteDynWildcardForParser(final String sql) {
        if (sql == null) return null;
        String s = sql;
        final String[] regs = new String[] {
                "(?i)\\bFROM\\s+([A-Za-z0-9_`\\\"\\.\\*]+)",
                "(?i)\\bJOIN\\s+([A-Za-z0-9_`\\\"\\.\\*]+)",
                "(?i)\\bINSERT\\s+INTO\\s+([A-Za-z0-9_`\\\"\\.\\*]+)",
                "(?i)\\bUPDATE\\s+([A-Za-z0-9_`\\\"\\.\\*]+)",
                "(?i)\\bDELETE\\s+FROM\\s+([A-Za-z0-9_`\\\"\\.\\*]+)"
        };
        for (final String re : regs) {
            final java.util.regex.Pattern p = java.util.regex.Pattern.compile(re);
            final java.util.regex.Matcher m = p.matcher(s);
            final StringBuffer sb = new StringBuffer();
            boolean any = false;
            while (m.find()) {
                final String ident = m.group(1);
                final String replaced = ident == null ? null : ident.replace("*", "DYN");
                if (replaced != null && !replaced.equals(ident)) {
                    final String whole = m.group(0).replace(ident, replaced);
                    m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(whole));
                    any = true;
                } else {
                    m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(m.group(0)));
                }
            }
            if (any) { m.appendTail(sb); s = sb.toString(); }
        }
        return s;
    }

    // 还原解析结果中的 DYN -> *
    private String restoreDynWildcard(final String name) {
        if (name == null) return null;
        return name.replace("DYN", "*");
    }
}
