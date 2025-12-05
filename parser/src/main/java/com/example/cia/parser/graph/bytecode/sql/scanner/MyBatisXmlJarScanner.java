package com.example.cia.parser.graph.bytecode.sql.scanner;

import com.example.cia.parser.model.ParsedSqlStatement;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Scans a JAR for MyBatis XML mapper resources and builds an index:
 * (namespace, id) -> ParsedSqlStatement.
 */
public interface MyBatisXmlJarScanner {
    void indexJar(Path jarPath);
    Optional<ParsedSqlStatement> find(String mapperNamespace, String id);
    List<ParsedSqlStatement> findAllInNamespace(String mapperNamespace);
}

