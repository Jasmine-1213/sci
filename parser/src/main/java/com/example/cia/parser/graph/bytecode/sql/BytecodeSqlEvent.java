package com.example.cia.parser.graph.bytecode.sql;

import com.example.cia.parser.model.ParsedSqlStatement;
import java.util.Objects;

/**
 * A single "method executes SQL" fact discovered from bytecode.
 */
public final class BytecodeSqlEvent {
    private final String sourceMethodFqn;  // normalized
    private final Integer lineNumber;      // may be null
    private final ParsedSqlStatement sql;  // includes framework/crud/tables/columns

    public BytecodeSqlEvent(final String sourceMethodFqn,
                            final Integer lineNumber,
                            final ParsedSqlStatement sql) {
        this.sourceMethodFqn = Objects.requireNonNull(sourceMethodFqn, "sourceMethodFqn");
        this.lineNumber = lineNumber;
        this.sql = Objects.requireNonNull(sql, "sql");
    }

    public String getSourceMethodFqn() { return sourceMethodFqn; }
    public Integer getLineNumber() { return lineNumber; }
    public ParsedSqlStatement getSql() { return sql; }
}

