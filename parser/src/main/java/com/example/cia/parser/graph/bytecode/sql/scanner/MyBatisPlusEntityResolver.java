package com.example.cia.parser.graph.bytecode.sql.scanner;

import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Resolves MyBatis-Plus entity mapping from bytecode.
 */
public interface MyBatisPlusEntityResolver {
    Optional<EntityMapping> resolveForMapper(Path jarPath, String mapperClassFqn);
    Optional<EntityMapping> resolveForService(Path jarPath, String serviceClassFqn);
    Optional<EntityMapping> resolveForEntity(Path jarPath, String entityClassFqn);

    final class EntityMapping {
        private final String entityFqn;
        private final String tableName;
        private final Map<String, String> fieldToColumn;
        private final Set<String> idColumns;

        public EntityMapping(final String entityFqn,
                             final String tableName,
                             final Map<String, String> fieldToColumn,
                             final Set<String> idColumns) {
            this.entityFqn = entityFqn;
            this.tableName = tableName;
            this.fieldToColumn = fieldToColumn;
            this.idColumns = idColumns;
        }

        public String getEntityFqn() { return entityFqn; }
        public String getTableName() { return tableName; }
        public Map<String, String> getFieldToColumn() { return fieldToColumn; }
        public Set<String> getIdColumns() { return idColumns; }
    }
}

