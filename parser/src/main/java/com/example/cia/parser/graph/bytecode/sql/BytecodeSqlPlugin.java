package com.example.cia.parser.graph.bytecode.sql;

/**
 * Plugin that analyzes a bytecode method for SQL execution
 * (MyBatis XML/Annotation, MyBatis-Plus, JdbcTemplate, etc.).
 */
public interface BytecodeSqlPlugin {
    String name();
    void analyze(BytecodeMethodContext context, SqlEmitSink sink);
}

