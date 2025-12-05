package com.example.cia.parser.model;

import java.util.Objects;

/**
 * 表示一次 SQL 中字段的使用：包含表名、列名以及在 SQL 中的角色（如 SELECT/WHERE 等）。
 */
public final class ParsedSqlColumnUse {

    private final String table;   // 原始或别名解析后的表名（尽量为真实表名）
    private final String column;  // 字段名
    private final SqlColumnRole role; // 使用角色

    public ParsedSqlColumnUse(final String table, final String column, final SqlColumnRole role) {
        this.table = table == null ? "" : table;
        this.column = Objects.requireNonNull(column, "column");
        this.role = Objects.requireNonNull(role, "role");
    }

    /**
     * 返回字段所在的表名（可能为空，当无法唯一确定或未解析时）。
     */
    public String getTable() {
        return table;
    }

    /**
     * 返回字段名。
     */
    public String getColumn() {
        return column;
    }

    /**
     * 返回字段在 SQL 中的使用角色。
     */
    public SqlColumnRole getRole() {
        return role;
    }
}