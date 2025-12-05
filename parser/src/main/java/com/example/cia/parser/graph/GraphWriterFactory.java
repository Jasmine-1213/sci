package com.example.cia.parser.graph;

import com.example.cia.parser.config.GraphIngestConfig;
import java.util.Optional;
import org.neo4j.driver.Driver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * GraphWriter factory backed by Spring-injected resources.
 */
@Component
public final class GraphWriterFactory {

    @Autowired(required = false)
    private Driver driver;

    public Optional<GraphWriter> createIfEnabled(final GraphIngestConfig config) {
        if (config == null || !config.isEnabled()) {
            return Optional.empty();
        }
        if ("neo4j".equalsIgnoreCase(config.getBackend())) {
            if (driver == null) {
                throw new IllegalStateException("No Neo4j Driver bean available. Configure cia.ingest.neo4j.* or provide a Driver bean.");
            }
            return Optional.of(new Neo4jGraphWriter(driver, false));
        }
        throw new IllegalStateException("Unsupported graph backend: " + config.getBackend());
    }
}