package com.example.cia.ingest.config;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * Tests validation logic for {@link Neo4jConnectionProperties}.
 */
public class Neo4jConnectionPropertiesTest {

    /**
     * Ensures validation fails when URI is missing.
     */
    @Test
    public void validateShouldThrowWhenUriMissing() {
        final Neo4jConnectionProperties properties = Neo4jConnectionProperties.builder()
            .username("neo4j")
            .password("secret")
            .build();
        assertThrows(IllegalArgumentException.class, properties::validate);
    }
}
