package com.example.cia.ingest.model;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Represents a graph relationship between two nodes.
 */
public final class GraphRelationship {

    private final String type;
    private final GraphNodeReference startNode;
    private final GraphNodeReference endNode;
    private final Map<String, Object> properties;

    /**
     * Creates a relationship definition.
     *
     * @param type relationship type
     * @param startNode starting node reference
     * @param endNode ending node reference
     * @param properties relationship properties
     */
    public GraphRelationship(final String type, final GraphNodeReference startNode,
                             final GraphNodeReference endNode, final Map<String, Object> properties) {
        this.type = Objects.requireNonNull(type, "type");
        this.startNode = Objects.requireNonNull(startNode, "startNode");
        this.endNode = Objects.requireNonNull(endNode, "endNode");
        this.properties = Collections.unmodifiableMap(new HashMap<>(Objects.requireNonNull(properties, "properties")));
    }

    public String getType() {
        return type;
    }

    public GraphNodeReference getStartNode() {
        return startNode;
    }

    public GraphNodeReference getEndNode() {
        return endNode;
    }

    public Map<String, Object> getProperties() {
        return properties;
    }
}
