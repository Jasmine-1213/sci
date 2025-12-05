package com.example.cia.parser.graph;

import com.example.cia.ingest.service.Neo4jIngestService;
import java.util.Objects;
import org.neo4j.driver.Driver;
import org.neo4j.driver.Session;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Neo4j graph writer. Performs a version-scoped purge before writing.
 */
public final class Neo4jGraphWriter implements GraphWriter {

    private static final Logger LOGGER = LoggerFactory.getLogger(Neo4jGraphWriter.class);

    private final Driver driver;
    private final Neo4jIngestService ingestService;
    private final boolean closeDriver;

    public Neo4jGraphWriter(final Driver driver) {
        this(driver, true);
    }

    public Neo4jGraphWriter(final Driver driver, final boolean closeDriver) {
        this.driver = Objects.requireNonNull(driver, "driver");
        this.ingestService = new Neo4jIngestService(driver);
        this.closeDriver = closeDriver;
    }

    @Override
    public void write(final GraphModel model) {
        Objects.requireNonNull(model, "model");
        final String versionId = findVersionId(model);
        try (Session session = driver.session()) {
            if (versionId != null && !versionId.trim().isEmpty()) {
                session.writeTransaction(tx -> {
                    final java.util.Map<String, Object> params = new java.util.HashMap<>();
                    params.put("vid", versionId);
                    params.put("prefix", versionId + "::");
                    tx.run("MATCH (n) WHERE n.ownerId = $vid OR n.ownerId STARTS WITH $prefix DETACH DELETE n", params);
                    tx.run("MATCH (v:Version {uid: $vid}) DETACH DELETE v", params);
                    return null;
                });
                LOGGER.info("Purged previous data for version ({}); writing new results", versionId);
            } else {
                session.writeTransaction(transaction -> {
                    transaction.run("MATCH (n) DETACH DELETE n");
                    return null;
                });
                LOGGER.info("No version node found; performing full purge before write");
            }
        }
        LOGGER.info("Writing graph: nodes={}, relationships={}", model.getNodes().size(),
                model.getRelationships().size());
        ingestService.ingestGraph(model.getNodes(), model.getRelationships());
    }

    private String findVersionId(final GraphModel model) {
        String vid = null;
        for (final com.example.cia.ingest.model.GraphNode n : model.getNodes()) {
            if (n.getReference() != null && "Version".equals(n.getReference().getLabel())) {
                final Object v = n.getProperties().get("uid");
                if (v != null) {
                    vid = String.valueOf(v);
                    break;
                }
            }
        }
        return vid;
    }

    @Override
    public void close() {
        if (closeDriver) {
            // Close Neo4j driver pool
            driver.close();
        }
    }
}