package com.example.cia.parser.graph.bytecode.sql;

import com.example.cia.ingest.model.GraphNodeReference;
import com.example.cia.parser.graph.GraphModelBuilder;
import com.example.cia.parser.graph.pipeline.GraphBuildContext;
import com.example.cia.parser.model.ParsedClass;
import com.example.cia.parser.model.ParsedMethod;
import com.example.cia.parser.model.ParsedSqlColumnUse;
import com.example.cia.parser.model.ParsedSqlStatement;
import com.example.cia.parser.model.SqlCrudType;

import java.util.*;

/**
 * Default sink that maps BytecodeSqlEvent to graph nodes/edges consistently with SqlSectionV2.
 */
public final class GraphSqlEmitSink implements SqlEmitSink {

    private final GraphBuildContext ctx;
    private final String ownerId; // GAV for external bytecode

    public GraphSqlEmitSink(final GraphBuildContext ctx, final String ownerId) {
        this.ctx = Objects.requireNonNull(ctx, "ctx");
        this.ownerId = ownerId;
    }

    @Override
    public void emit(final BytecodeSqlEvent event) {
        if (event == null || event.getSql() == null) return;
        final GraphModelBuilder.GraphAccumulator acc = ctx.getAccumulator();
        final String versionId = ctx.getVersionId();
        final ParsedSqlStatement stmt = event.getSql();

        // SQL node
        final GraphNodeReference sqlRef = new GraphNodeReference("SQL", "uid", com.example.cia.parser.graph.GraphUtil.sqlUid((ownerId == null ? versionId : ownerId), stmt.getIdentifier()));
        final Map<String, Object> sqlProps = new HashMap<>();
        sqlProps.put("identifier", stmt.getIdentifier());
        sqlProps.put("mapperNamespace", stmt.getMapperNamespace());
        sqlProps.put("mapperId", stmt.getMapperId());
        sqlProps.put("rawSql", stmt.getRawSql());
        sqlProps.put("framework", stmt.getFramework());
        sqlProps.put("crudType", stmt.getCrudType() == null ? SqlCrudType.UNKNOWN.name() : stmt.getCrudType().name());
        sqlProps.put("ownerId", ownerId == null ? versionId : ownerId);
        sqlProps.put("module", ctx.getModuleName());
        acc.mergeNode(sqlRef, sqlProps);
        acc.mergeRelationship("HAS_SQL", ctx.getVersionRef(), sqlRef, Collections.emptyMap(), null);

        final SqlCrudType crudType = stmt.getCrudType() == null ? SqlCrudType.UNKNOWN : stmt.getCrudType();

        // Tables
        final Set<String> seenTables = new LinkedHashSet<>();
        for (final String rawTableName : stmt.getTables()) {
            final TableIdentity tId = TableIdentity.fromRaw(rawTableName);
            if (!tId.isValid() || !seenTables.add(tId.getQualifiedName())) continue;
            final GraphNodeReference tableRef = new GraphNodeReference("DBTable", "qualifiedName", tId.getQualifiedName());
            final Map<String, Object> tableProps = new HashMap<>();
            tableProps.put("qualifiedName", tId.getQualifiedName());
            tableProps.put("schema", tId.getSchema());
            tableProps.put("name", tId.getName());
            tableProps.put("rawName", tId.getRaw());
            tableProps.put("ownerId", versionId);
            acc.mergeNode(tableRef, tableProps);
            final Map<String, Object> relProps = new HashMap<>();
            relProps.put("crudType", crudType.name());
            relProps.put("versionId", versionId);
            acc.mergeRelationship("SQL_TOUCHES_TABLE", sqlRef, tableRef, relProps, null);
        }

        // Columns
        final List<String> stmtTables = stmt.getTables();
        final Set<String> seenCols = new LinkedHashSet<>();
        final Map<String, Set<String>> rolesByCol = new HashMap<>();
        for (final ParsedSqlColumnUse use : stmt.getColumnUses()) {
            String col = use.getColumn() == null ? "" : use.getColumn().replace("`", "").replace("\"", "").trim();
            if (col.isEmpty()) continue;
            final String colUpper = col.toUpperCase(Locale.ENGLISH);
            String rawTable = use.getTable();
            if ((rawTable == null || rawTable.trim().isEmpty()) && stmtTables != null && stmtTables.size() == 1) {
                rawTable = stmtTables.get(0);
            }
            final TableIdentity tId2 = TableIdentity.fromRaw(rawTable);
            if (!tId2.isValid()) continue;
            final String colQualified = tId2.getQualifiedName() + "." + colUpper;
            if (seenCols.add(colQualified)) {
                final GraphNodeReference tableRef2 = new GraphNodeReference("DBTable", "qualifiedName", tId2.getQualifiedName());
                final GraphNodeReference colRef = new GraphNodeReference("DBColumn", "qualifiedName", colQualified);
                final Map<String, Object> colProps = new HashMap<>();
                colProps.put("qualifiedName", colQualified);
                colProps.put("schema", tId2.getSchema());
                colProps.put("table", tId2.getName());
                colProps.put("column", colUpper);
                colProps.put("rawColumn", use.getColumn());
                acc.mergeNode(colRef, colProps);
                acc.mergeRelationship("HAS_COLUMN", tableRef2, colRef, Collections.emptyMap(), null);
            }
            final Set<String> roleSet = rolesByCol.computeIfAbsent(colQualified, k -> new LinkedHashSet<>());
            if (use.getRole() != null) roleSet.add(use.getRole().name());
        }
        for (final Map.Entry<String, Set<String>> e : rolesByCol.entrySet()) {
            final String colQualified = e.getKey();
            final GraphNodeReference colRef = new GraphNodeReference("DBColumn", "qualifiedName", colQualified);
            final Map<String, Object> relColProps = new HashMap<>();
            relColProps.put("roles", new ArrayList<>(e.getValue()));
            relColProps.put("crudType", crudType.name());
            relColProps.put("versionId", versionId);
            acc.mergeRelationship("SQL_TOUCHES_COLUMN", sqlRef, colRef, relColProps, null);
        }

        // Method -> SQL
        if (event.getSourceMethodFqn() != null) {
            final GraphNodeReference mRef = new GraphNodeReference("Method", "uid", com.example.cia.parser.graph.GraphUtil.methodUid((ownerId == null ? versionId : ownerId), com.example.cia.parser.graph.GraphUtil.norm(event.getSourceMethodFqn())));
            final Map<String, Object> relProps = new HashMap<>();
            relProps.put("source", "BYTECODE");
            acc.mergeRelationship("EXECUTES_SQL", mRef, sqlRef, relProps, event.getLineNumber());
        }
    }

    /** Table identity normalization (schema.name -> UPPER qualified name). */
    private static final class TableIdentity {
        private final String raw;
        private final String schema;
        private final String name;
        private final String qualifiedName;
        private TableIdentity(final String raw, final String schema, final String name, final String qualifiedName) {
            this.raw = raw; this.schema = schema; this.name = name; this.qualifiedName = qualifiedName;
        }
        static TableIdentity fromRaw(final String rawTable) {
            if (rawTable == null) return new TableIdentity("", "", "", "");
            final String sanitized = rawTable.replace("`", "").replace("\"", "").trim();
            if (sanitized.isEmpty()) return new TableIdentity("", "", "", "");
            final String[] parts = sanitized.split("\\.", 2);
            final String schema = parts.length > 1 ? parts[0].trim() : "";
            final String name = parts.length > 1 ? parts[1].trim() : parts[0].trim();
            final String qualified = schema.isEmpty() ? name : schema + "." + name;
            final String normalized = qualified.toUpperCase(Locale.ENGLISH);
            return new TableIdentity(sanitized, schema, name, normalized);
        }
        boolean isValid() { return !qualifiedName.isEmpty(); }
        String getRaw() { return raw; }
        String getSchema() { return schema; }
        String getName() { return name; }
        String getQualifiedName() { return qualifiedName; }
    }
}



