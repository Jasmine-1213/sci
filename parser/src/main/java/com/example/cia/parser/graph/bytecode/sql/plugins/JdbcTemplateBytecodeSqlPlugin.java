package com.example.cia.parser.graph.bytecode.sql.plugins;

import com.example.cia.parser.graph.bytecode.sql.BytecodeMethodContext;
import com.example.cia.parser.graph.bytecode.sql.BytecodeSqlEvent;
import com.example.cia.parser.graph.bytecode.sql.BytecodeSqlPlugin;
import com.example.cia.parser.graph.bytecode.sql.SqlEmitSink;
import com.example.cia.parser.graph.bytecode.sql.scanner.JdbcBytecodeSqlSniffer;
import com.example.cia.parser.graph.bytecode.sql.scanner.SimpleJdbcBytecodeSqlSniffer;
import com.example.cia.parser.model.ParsedSqlColumnUse;
import com.example.cia.parser.model.ParsedSqlStatement;
import com.example.cia.parser.model.SqlCrudType;
import com.example.cia.parser.service.SqlColumnUsageExtractor;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.Statements;
import net.sf.jsqlparser.util.TablesNamesFinder;

import java.util.*;

public final class JdbcTemplateBytecodeSqlPlugin implements BytecodeSqlPlugin {

    private static final java.util.regex.Pattern NAMED_PARAM = java.util.regex.Pattern.compile(":[A-Za-z0-9_]+\\b");

    private final JdbcBytecodeSqlSniffer sniffer = new SimpleJdbcBytecodeSqlSniffer();
    private final SqlColumnUsageExtractor columnExtractor = new SqlColumnUsageExtractor();

    @Override public String name() { return "JDBC_BYTECODE"; }

    @Override
    public void analyze(final BytecodeMethodContext context, final SqlEmitSink sink) {
        final List<JdbcBytecodeSqlSniffer.SqlSnippet> list = sniffer.sniff(context.getJarPath(), context.getClassInfo(), context.getMethodInfo());
        if (list == null || list.isEmpty()) return;
        final String caller = com.example.cia.parser.util.FqnNormalizer.normalizeMethodFqn(context.getMethodInfo().getMethodFqn());
        for (final JdbcBytecodeSqlSniffer.SqlSnippet sn : list) {
            final String raw = sanitizeNamedParam(sn.getRawSql());
            final ParsedSqlStatement stmt = buildParsed(context, raw, sn.getCrudType());
            sink.emit(new BytecodeSqlEvent(caller, sn.getLineNumber(), stmt));
        }
    }

    private ParsedSqlStatement buildParsed(final BytecodeMethodContext ctx, final String rawSql, final SqlCrudType crudType) {
        final String id = "jdbc:" + ctx.getClassInfo().getClassFqn() + "#" + extractMethodName(ctx.getMethodInfo().getMethodFqn()) + ":" + (rawSql == null ? 0 : Math.abs(rawSql.hashCode()));
        final ParsedSqlStatement.Builder b = new ParsedSqlStatement.Builder()
                .identifier(id)
                .mapperNamespace(ctx.getClassInfo().getClassFqn())
                .mapperId(extractMethodName(ctx.getMethodInfo().getMethodFqn()))
                .rawSql(rawSql)
                .crudType(crudType == null ? SqlCrudType.UNKNOWN : crudType)
                .framework("JDBC_TEMPLATE");
        try {
            final String sqlPlusSemi = rawSql == null ? "" : (rawSql.endsWith(";") ? rawSql : rawSql + ";");
            final Statements statements = CCJSqlParserUtil.parseStatements(sqlPlusSemi);
            final TablesNamesFinder finder = new TablesNamesFinder();
            for (final Statement st : statements.getStatements()) {
                for (final String t : finder.getTableList(st)) b.addTable(t);
                for (final ParsedSqlColumnUse use : columnExtractor.extractFromStatement(st)) {
                    b.addColumnUse(use.getTable(), use.getColumn(), use.getRole());
                }
            }
        } catch (JSQLParserException ignore) {}
        return b.build();
    }

    private String extractMethodName(final String methodFqn) {
        if (methodFqn == null) return null;
        final int h = methodFqn.indexOf('#');
        if (h < 0) return null;
        final int lp = methodFqn.indexOf('(', h + 1);
        return lp > h ? methodFqn.substring(h + 1, lp) : methodFqn.substring(h + 1);
    }

    private String sanitizeNamedParam(final String sql) {
        if (sql == null) return null;
        return NAMED_PARAM.matcher(sql).replaceAll("?");
    }
}


