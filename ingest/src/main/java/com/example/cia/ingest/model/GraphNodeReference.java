package com.example.cia.ingest.model;

import java.util.Objects;

/**
 * Lightweight reference to a node using label and key property/value pair.
 */
public final class GraphNodeReference {

    private final String label;
    private final String keyProperty;
    private final Object keyValue;

    /**
     * Creates a new node reference.
     *
     * @param label node label
     * @param keyProperty property serving as unique identifier
     * @param keyValue value of the unique identifier
     */
    public GraphNodeReference(final String label, final String keyProperty, final Object keyValue) {
        this.label = Objects.requireNonNull(label, "label");
        this.keyProperty = Objects.requireNonNull(keyProperty, "keyProperty");
        this.keyValue = Objects.requireNonNull(keyValue, "keyValue");
    }

    public String getLabel() {
        return label;
    }

    public String getKeyProperty() {
        return keyProperty;
    }

    public Object getKeyValue() {
        return keyValue;
    }
}
