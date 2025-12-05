package com.example.cia.parser.graph.bytecode.sql.scanner;

import com.example.cia.parser.bytecode.BytecodeClassInfo;
import com.example.cia.parser.bytecode.BytecodeMethodInfo;
import com.example.cia.parser.model.SqlCrudType;
import java.nio.file.Path;
import java.util.List;

/**
 * Inspects bytecode instructions to find JDBC-style SQL strings
 * (JdbcTemplate/NamedParameterJdbcTemplate/prepareStatement).
 */
public interface JdbcBytecodeSqlSniffer {
    List<SqlSnippet> sniff(Path jarPath, BytecodeClassInfo classInfo, BytecodeMethodInfo methodInfo);

    final class SqlSnippet {
        private final String rawSql;
        private final SqlCrudType crudType;  // may be UNKNOWN
        private final Integer lineNumber;    // may be null

        public SqlSnippet(final String rawSql, final SqlCrudType crudType, final Integer lineNumber) {
            this.rawSql = rawSql;
            this.crudType = crudType == null ? SqlCrudType.UNKNOWN : crudType;
            this.lineNumber = lineNumber;
        }

        public String getRawSql() { return rawSql; }
        public SqlCrudType getCrudType() { return crudType; }
        public Integer getLineNumber() { return lineNumber; }
    }
}

