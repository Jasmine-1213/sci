package com.example.cia.parser.service;

import com.example.cia.parser.model.ParsedSqlColumnUse;
import com.example.cia.parser.model.SqlColumnRole;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.ExpressionVisitorAdapter;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.select.FromItem;
import net.sf.jsqlparser.statement.select.Join;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SelectBody;
import net.sf.jsqlparser.statement.select.SelectExpressionItem;
import net.sf.jsqlparser.statement.select.SelectItem;
import net.sf.jsqlparser.statement.select.SetOperationList;
import net.sf.jsqlparser.statement.select.SubJoin;
import net.sf.jsqlparser.statement.select.SubSelect;
import net.sf.jsqlparser.statement.select.WithItem;
import net.sf.jsqlparser.statement.update.Update;

/**
 * 使用 JSqlParser 提取 SQL 中的字段使用情况（带角色）。
 *
 * 兼容不同版本 API：对部分方法使用反射，避免编译期依赖导致报错。
 */
public final class SqlColumnUsageExtractor {

    /**
     * 从原始 SQL 文本中提取字段使用集合。
     */
    public List<ParsedSqlColumnUse> extractFromRawSql(final String rawSql) {
        if (rawSql == null || rawSql.trim().isEmpty()) {
            return new ArrayList<>();
        }
        try {
            final Statement statement = CCJSqlParserUtil.parse(rawSql);
            return extractFromStatement(statement);
        } catch (JSQLParserException e) {
            return new ArrayList<>();
        }
    }

    /**
     * 从解析后的 Statement 提取字段使用集合。
     */
    public List<ParsedSqlColumnUse> extractFromStatement(final Statement statement) {
        Objects.requireNonNull(statement, "statement");
        final List<ParsedSqlColumnUse> result = new ArrayList<>();
        if (statement instanceof Select) {
            final Select select = (Select) statement;
            handleSelectBody(select.getSelectBody(), result);
            // 兼容 WITH (CTE)
            try {
                final List<WithItem> withs = select.getWithItemsList();
                if (withs != null) {
                    for (WithItem wi : withs) {
                        // 不同版本 WithItem 可能不提供 selectBody 访问器，尝试反射
                        try {
                            final Method m = wi.getClass().getMethod("getSelectBody");
                            final Object sb = m.invoke(wi);
                            if (sb instanceof SelectBody) {
                                handleSelectBody((SelectBody) sb, result);
                            }
                        } catch (Exception ignore) {
                            // ignore when API not available
                        }
                    }
                }
            } catch (NoSuchMethodError err) {
                // ignore
            }
        } else if (statement instanceof Insert) {
            handleInsert((Insert) statement, result);
        } else if (statement instanceof Update) {
            handleUpdate((Update) statement, result);
        } else if (statement instanceof Delete) {
            handleDelete((Delete) statement, result);
        }
        return result;
    }

    private void handleSelectBody(final SelectBody body, final List<ParsedSqlColumnUse> out) {
        if (body == null) return;
        if (body instanceof PlainSelect) {
            handlePlainSelect((PlainSelect) body, out);
            return;
        }
        if (body instanceof SetOperationList) {
            for (SelectBody sb : ((SetOperationList) body).getSelects()) {
                handleSelectBody(sb, out);
            }
            return;
        }
        // WithItem 通常存在于 Select.withItemsList，此处无需处理
    }

    /**
     * 处理简单 SELECT 语句，采集 SELECT/WHERE/JOIN/GROUP/ORDER 子句出现的列。
     */
    private void handlePlainSelect(final PlainSelect ps, final List<ParsedSqlColumnUse> out) {
        final Map<String, String> alias2Table = new HashMap<>();
        final Set<String> tables = new LinkedHashSet<>();
        // FROM 主表
        registerFromItem(ps.getFromItem(), alias2Table, tables);
        // JOIN 条件
        if (ps.getJoins() != null) {
            for (Join join : ps.getJoins()) {
                if (join.getRightItem() != null) {
                    registerFromItem(join.getRightItem(), alias2Table, tables);
                }
                if (join.getOnExpressions() != null) {
                    for (Expression onExpr : join.getOnExpressions()) {
                        collectColumnsFromExpression(onExpr, alias2Table, tables, SqlColumnRole.JOIN, out);
                    }
                } else if (join.getOnExpression() != null) { // 兼容旧 API
                    collectColumnsFromExpression(join.getOnExpression(), alias2Table, tables, SqlColumnRole.JOIN, out);
                }
            }
        }
        // SELECT 列
        if (ps.getSelectItems() != null) {
            for (SelectItem item : ps.getSelectItems()) {
                if (item instanceof SelectExpressionItem) {
                    final SelectExpressionItem sei = (SelectExpressionItem) item;
                    final Expression expr = sei.getExpression();
                    if (expr != null) {
                        collectColumnsFromExpression(expr, alias2Table, tables, SqlColumnRole.SELECT, out);
                    }
                } else {
                    // AllColumns / AllTableColumns: 忽略（无法细化至具体列）
                }
            }
        }
        // WHERE
        if (ps.getWhere() != null) {
            collectColumnsFromExpression(ps.getWhere(), alias2Table, tables, SqlColumnRole.WHERE, out);
        }
        // GROUP BY（不同版本 API 差异，使用反射读取表达式列表）
        if (ps.getGroupBy() != null) {
            List<?> list = null;
            try {
                final Method g1 = ps.getGroupBy().getClass().getMethod("getGroupByExpressions");
                list = (List<?>) g1.invoke(ps.getGroupBy());
            } catch (NoSuchMethodException nsme) {
                try {
                    final Method g2 = ps.getGroupBy().getClass().getMethod("getGroupByExpressionList");
                    list = (List<?>) g2.invoke(ps.getGroupBy());
                } catch (Exception ignore2) { /* ignore */ }
            } catch (Exception ignore) { /* ignore */ }
            if (list != null) {
                for (Object obj : list) {
                    if (obj instanceof Expression) {
                        collectColumnsFromExpression((Expression) obj, alias2Table, tables, SqlColumnRole.GROUP, out);
                    }
                }
            }
        }
        // ORDER BY
        if (ps.getOrderByElements() != null) {
            ps.getOrderByElements().forEach(obe -> {
                if (obe.getExpression() != null) {
                    collectColumnsFromExpression(obe.getExpression(), alias2Table, tables, SqlColumnRole.ORDER, out);
                }
            });
        }
        // 子查询递归
        if (ps.getFromItem() instanceof SubSelect) {
            handleSelectBody(((SubSelect) ps.getFromItem()).getSelectBody(), out);
        }
        if (ps.getJoins() != null) {
            for (Join join : ps.getJoins()) {
                if (join.getRightItem() instanceof SubSelect) {
                    handleSelectBody(((SubSelect) join.getRightItem()).getSelectBody(), out);
                }
            }
        }
    }

    private void handleInsert(final Insert insert, final List<ParsedSqlColumnUse> out) {
        final Map<String, String> alias2Table = new HashMap<>();
        final Set<String> tables = new LinkedHashSet<>();
        if (insert.getTable() != null) {
            final String tName = normalizeTable(insert.getTable());
            tables.add(tName);
            if (insert.getTable().getAlias() != null) {
                alias2Table.put(insert.getTable().getAlias().getName(), tName);
            }
        }
        if (insert.getColumns() != null) {
            for (Column c : insert.getColumns()) {
                registerColumn(c, alias2Table, tables, SqlColumnRole.INSERT, out);
            }
        }
        if (insert.getSelect() != null) {
            handleSelectBody(insert.getSelect().getSelectBody(), out);
        }
    }

    private void handleUpdate(final Update update, final List<ParsedSqlColumnUse> out) {
        final Map<String, String> alias2Table = new HashMap<>();
        final Set<String> tables = new LinkedHashSet<>();
        if (update.getTable() != null) {
            final String tName = normalizeTable(update.getTable());
            tables.add(tName);
            if (update.getTable().getAlias() != null) {
                alias2Table.put(update.getTable().getAlias().getName(), tName);
            }
        }
        if (update.getJoins() != null) {
            for (Join join : update.getJoins()) {
                if (join.getRightItem() != null) {
                    registerFromItem(join.getRightItem(), alias2Table, tables);
                }
                if (join.getOnExpressions() != null) {
                    for (Expression onExpr : join.getOnExpressions()) {
                        collectColumnsFromExpression(onExpr, alias2Table, tables, SqlColumnRole.JOIN, out);
                    }
                } else if (join.getOnExpression() != null) {
                    collectColumnsFromExpression(join.getOnExpression(), alias2Table, tables, SqlColumnRole.JOIN, out);
                }
            }
        }
        // UPDATE SET 列：优先使用新 API（UpdateSets），否则回退旧 API
        try {
            final Method m = update.getClass().getMethod("getUpdateSets");
            final List<?> sets = (List<?>) m.invoke(update);
            if (sets != null) {
                for (Object us : sets) {
                    try {
                        final Method getCols = us.getClass().getMethod("getColumns");
                        final List<?> cols = (List<?>) getCols.invoke(us);
                        if (cols != null) {
                            for (Object c : cols) {
                                if (c instanceof Column) {
                                    registerColumn((Column) c, alias2Table, tables, SqlColumnRole.UPDATE, out);
                                }
                            }
                        }
                    } catch (Exception ignoreInner) { /* ignore single set errors */ }
                }
            }
        } catch (NoSuchMethodException nsme) {
            if (update.getColumns() != null) {
                for (Column c : update.getColumns()) {
                    registerColumn(c, alias2Table, tables, SqlColumnRole.UPDATE, out);
                }
            }
        } catch (Exception ignore) { /* ignore */ }
        if (update.getWhere() != null) {
            collectColumnsFromExpression(update.getWhere(), alias2Table, tables, SqlColumnRole.WHERE, out);
        }
    }

    private void handleDelete(final Delete delete, final List<ParsedSqlColumnUse> out) {
        final Map<String, String> alias2Table = new HashMap<>();
        final Set<String> tables = new LinkedHashSet<>();
        if (delete.getTable() != null) {
            final String tName = normalizeTable(delete.getTable());
            tables.add(tName);
            if (delete.getTable().getAlias() != null) {
                alias2Table.put(delete.getTable().getAlias().getName(), tName);
            }
        }
        if (delete.getJoins() != null) {
            for (Join join : delete.getJoins()) {
                if (join.getRightItem() != null) {
                    registerFromItem(join.getRightItem(), alias2Table, tables);
                }
                if (join.getOnExpressions() != null) {
                    for (Expression onExpr : join.getOnExpressions()) {
                        collectColumnsFromExpression(onExpr, alias2Table, tables, SqlColumnRole.JOIN, out);
                    }
                } else if (join.getOnExpression() != null) {
                    collectColumnsFromExpression(join.getOnExpression(), alias2Table, tables, SqlColumnRole.JOIN, out);
                }
            }
        }
        if (delete.getWhere() != null) {
            collectColumnsFromExpression(delete.getWhere(), alias2Table, tables, SqlColumnRole.WHERE, out);
        }
    }

    private void registerFromItem(final FromItem fromItem, final Map<String, String> alias2Table, final Set<String> tables) {
        if (fromItem == null) return;
        if (fromItem instanceof Table) {
            final Table t = (Table) fromItem;
            final String tName = normalizeTable(t);
            tables.add(tName);
            if (t.getAlias() != null) {
                alias2Table.put(t.getAlias().getName(), tName);
            }
        } else if (fromItem instanceof SubJoin) {
            final SubJoin sj = (SubJoin) fromItem;
            registerFromItem(sj.getLeft(), alias2Table, tables);
            // 兼容 SubJoin：getJoin() / getJoinList()
            try {
                final Method m = sj.getClass().getMethod("getJoin");
                final Object j = m.invoke(sj);
                if (j instanceof Join) {
                    final Join jn = (Join) j;
                    if (jn.getRightItem() != null) registerFromItem(jn.getRightItem(), alias2Table, tables);
                }
            } catch (NoSuchMethodException nsme) {
                try {
                    final Method m2 = sj.getClass().getMethod("getJoinList");
                    final List<?> joins = (List<?>) m2.invoke(sj);
                    if (joins != null) {
                        for (Object jo : joins) {
                            if (jo instanceof Join) {
                                final Join jn2 = (Join) jo;
                                if (jn2.getRightItem() != null) registerFromItem(jn2.getRightItem(), alias2Table, tables);
                            }
                        }
                    }
                } catch (Exception ignore2) { /* ignore */ }
            } catch (Exception ignore) { /* ignore */ }
        } else if (fromItem instanceof SubSelect) {
            // 子查询中的列会在 handleSelectBody 中递归处理
        }
    }

    private void collectColumnsFromExpression(final Expression expr, final Map<String, String> alias2Table,
                                              final Set<String> tables, final SqlColumnRole role,
                                              final List<ParsedSqlColumnUse> out) {
        if (expr == null) return;
        expr.accept(new ExpressionVisitorAdapter() {
            @Override
            public void visit(final Column column) {
                registerColumn(column, alias2Table, tables, role, out);
            }
        });
    }

    private void registerColumn(final Column column, final Map<String, String> alias2Table,
                                final Set<String> tables, final SqlColumnRole role,
                                final List<ParsedSqlColumnUse> out) {
        if (column == null) return;
        final String colName = column.getColumnName();
        String tableName = null;
        if (column.getTable() != null && column.getTable().getName() != null && !column.getTable().getName().isEmpty()) {
            final String ref = column.getTable().getName(); // 可能是别名或表名
            tableName = alias2Table.getOrDefault(ref, ref);
        }
        if (tableName == null || tableName.trim().isEmpty()) {
            // 未指明归属：若仅 1 张表，归属该表，否则忽略
            if (tables.size() == 1) {
                tableName = tables.iterator().next();
            }
        }
        out.add(new ParsedSqlColumnUse(tableName == null ? "" : tableName, colName, role));
    }

    private String normalizeTable(final Table t) {
        if (t == null || t.getName() == null) return "";
        String raw = t.getName().replace("`", "").replace("\"", "").trim();
        if (raw.isEmpty()) return raw;
        if (raw.contains(".")) {
            final String[] parts = raw.split("\\.", 2);
            final String schema = parts[0].trim();
            final String name = parts[1].trim();
            return (schema + "." + name).toUpperCase(Locale.ENGLISH);
        }
        return raw.toUpperCase(Locale.ENGLISH);
    }
}