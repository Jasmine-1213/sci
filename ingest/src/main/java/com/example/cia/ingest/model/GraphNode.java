package com.example.cia.ingest.model;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Represents a graph node with label, identifying key and properties.
 */
public final class GraphNode {

    private final GraphNodeReference reference;
    private final Map<String, Object> properties;

    /**
     * Creates a node definition.
     *
     * @param reference node identity reference
     * @param properties additional properties aside from the key
     */
    public GraphNode(final GraphNodeReference reference, final Map<String, Object> properties) {
        this.reference = Objects.requireNonNull(reference, "reference");
        final Map<String, Object> mergedProperties = new HashMap<>(Objects.requireNonNull(properties, "properties"));
        mergedProperties.put(reference.getKeyProperty(), reference.getKeyValue());
        this.properties = Collections.unmodifiableMap(mergedProperties);
    }

    public GraphNodeReference getReference() {
        return reference;
    }

    public Map<String, Object> getProperties() {
        return properties;
    }
}
