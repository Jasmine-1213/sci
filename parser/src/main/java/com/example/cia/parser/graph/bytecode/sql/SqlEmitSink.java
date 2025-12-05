package com.example.cia.parser.graph.bytecode.sql;

/**
 * Sink for SQL events discovered by SQL bytecode plugins.
 */
public interface SqlEmitSink {
    void emit(BytecodeSqlEvent event);
}

