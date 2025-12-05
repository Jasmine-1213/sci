package com.example.cia.parser.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Aggregated result for a parsed Java source file, including structural classes,
 * HTTP services, and optionally SQL statements discovered during analysis.
 */
public final class JavaSourceSummary {

    private final List<ParsedClass> classes;
    private final List<HttpServiceEndpoint> httpServices;
    private final List<ParsedSqlStatement> sqlStatements;

    public JavaSourceSummary(final List<ParsedClass> classes, final List<HttpServiceEndpoint> httpServices) {
        this(classes, httpServices, Collections.emptyList());
    }

    public JavaSourceSummary(final List<ParsedClass> classes,
                             final List<HttpServiceEndpoint> httpServices,
                             final List<ParsedSqlStatement> sqlStatements) {
        this.classes = classes == null
            ? Collections.emptyList()
            : Collections.unmodifiableList(new ArrayList<>(classes));
        this.httpServices = httpServices == null
            ? Collections.emptyList()
            : Collections.unmodifiableList(new ArrayList<>(httpServices));
        this.sqlStatements = sqlStatements == null
            ? Collections.emptyList()
            : Collections.unmodifiableList(new ArrayList<>(sqlStatements));
    }

    public List<ParsedClass> getClasses() {
        return classes;
    }

    public List<HttpServiceEndpoint> getHttpServices() {
        return httpServices;
    }

    public List<ParsedSqlStatement> getSqlStatements() {
        return sqlStatements;
    }
}
