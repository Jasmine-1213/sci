package com.example.cia.parser.engine;

import com.example.cia.parser.model.HttpServiceEndpoint;
import com.example.cia.parser.model.ParsedSqlStatement;

/**
 * A sink that plugins can use to emit results.
 */
public interface PluginSinks {
    void emitSql(ParsedSqlStatement stmt);
    void emitHttp(HttpServiceEndpoint endpoint);
}

