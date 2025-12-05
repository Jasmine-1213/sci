package com.example.cia.parser.model;

/**
 * Source of an HTTP service definition.
 */
public enum HttpServiceSource {
    /**
     * Service discovered directly from HTTP mapping annotations on controller methods.
     */
    ANNOTATION,

    /**
     * Service defined through external unified-entry route configuration.
     */
    ROUTE_CONFIG
}
