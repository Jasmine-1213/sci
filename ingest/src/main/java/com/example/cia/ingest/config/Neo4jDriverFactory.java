package com.example.cia.ingest.config;

import org.neo4j.driver.AuthTokens;
import org.neo4j.driver.Config;
import org.neo4j.driver.Driver;
import org.neo4j.driver.GraphDatabase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Factory responsible for constructing Neo4j {@link Driver} instances.
 */
public final class Neo4jDriverFactory {

    private static final Logger LOGGER = LoggerFactory.getLogger(Neo4jDriverFactory.class);

    /**
     * Builds a {@link Driver} from the provided connection properties.
     *
     * @param properties connection properties describing URI, credentials and tuning options
     * @return configured Neo4j driver
     */
    public Driver createDriver(final Neo4jConnectionProperties properties) {
        properties.validate();
        final Config.ConfigBuilder builder = Config.builder().withMaxConnectionPoolSize(properties.getMaxConnectionPoolSize());
        if (!properties.isUseEncryption()) {
            builder.withoutEncryption();
        }
        // Log minimal connection footprint to trace graphs of different environments.
        LOGGER.info("Creating Neo4j driver for {}", properties.getUri());
        return GraphDatabase.driver(properties.getUri(),
            AuthTokens.basic(properties.getUsername(), properties.getPassword()),
            builder.build());
    }
}
