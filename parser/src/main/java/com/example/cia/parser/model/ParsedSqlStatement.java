package com.example.cia.parser.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 保存从源码或资源中发现的 SQL 语句的元数据信息。
 */
public final class ParsedSqlStatement {

    private final String identifier;        // 在来源中的标识（如 Mapper XML 的 id）
    private final String mapperNamespace;    // MyBatis Mapper 命名空间
    private final String mapperId;           // MyBatis Mapper 中的语句 id
    private final String rawSql;             // 原始 SQL 文本（可能经简单清洗）
    private final String framework;          // 产生该SQL的来源/框架类型（JDBC_TEMPLATE/MYBATIS_XML/MYBATIS_PLUS/SQL_FILE等)
    private final SqlCrudType crudType;      // SQL 的 CRUD 类型
    private final List<String> tables;       // 语句涉及的表集合（原始名）
    private final List<ParsedSqlColumnUse> columnUses; // 字段级使用集合

    private ParsedSqlStatement(final Builder builder) {
        this.identifier = builder.identifier;
        this.mapperNamespace = builder.mapperNamespace;
        this.mapperId = builder.mapperId;
        this.rawSql = builder.rawSql;
        this.crudType = builder.crudType;
        this.framework = builder.framework;
        this.tables = Collections.unmodifiableList(new ArrayList<>(builder.tables));
        this.columnUses = Collections.unmodifiableList(new ArrayList<>(builder.columnUses));
    }

    public String getIdentifier() {
        return identifier;
    }

    public String getMapperNamespace() {
        return mapperNamespace;
    }

    public String getMapperId() {
        return mapperId;
    }

    public String getRawSql() {
        return rawSql;
    }

    public SqlCrudType getCrudType() {
        return crudType;
    }

    /**
     * 返回该 SQL 的框架/来源类型（如 JDBC_TEMPLATE、MYBATIS_XML、MYBATIS_PLUS、SQL_FILE）。
     */
    public String getFramework() {
        return framework;
    }


    public List<String> getTables() {
        return tables;
    }

    /**
     * 返回解析出的字段级使用集合。
     */
    public List<ParsedSqlColumnUse> getColumnUses() {
        return columnUses;
    }

    /**
     * Builder for {@link ParsedSqlStatement}.
     */
    public static final class Builder {

        private String identifier;
        private String mapperNamespace;
        private String mapperId;
        private String rawSql;
        private SqlCrudType crudType = SqlCrudType.UNKNOWN;
        private String framework;
        private List<String> tables = new ArrayList<>();
        private List<ParsedSqlColumnUse> columnUses = new ArrayList<>();

        public Builder identifier(final String identifier) {
            this.identifier = identifier;
            return this;
        }

        public Builder mapperNamespace(final String mapperNamespace) {
            this.mapperNamespace = mapperNamespace;
            return this;
        }

        public Builder mapperId(final String mapperId) {
            this.mapperId = mapperId;
            return this;
        }

        public Builder rawSql(final String rawSql) {
            this.rawSql = rawSql;
            return this;
        }

        public Builder crudType(final SqlCrudType crudType) {
            this.crudType = crudType;
            return this;
        }

        /**
         * 设置 SQL 的框架/来源类型（如 JDBC_TEMPLATE、MYBATIS_XML、MYBATIS_PLUS、SQL_FILE）。
         */
        public Builder framework(final String framework) {
            this.framework = framework;
            return this;
        }


        public Builder addTable(final String table) {
            this.tables.add(table);
            return this;
        }

        public Builder tables(final List<String> tables) {
            this.tables = new ArrayList<>(tables);
            return this;
        }

        /**
         * 增加一条字段使用记录。
         */
        public Builder addColumnUse(final String table, final String column, final SqlColumnRole role) {
            this.columnUses.add(new ParsedSqlColumnUse(table, column, role));
            return this;
        }

        /**
         * 批量设置字段使用集合。
         */
        public Builder columnUses(final List<ParsedSqlColumnUse> columnUses) {
            this.columnUses = new ArrayList<>(columnUses);
            return this;
        }

        public ParsedSqlStatement build() {
            return new ParsedSqlStatement(this);
        }
    }
}
