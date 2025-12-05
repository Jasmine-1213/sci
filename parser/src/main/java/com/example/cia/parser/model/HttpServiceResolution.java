package com.example.cia.parser.model;

/**
 * Resolution status for HTTP service detection.
 */
public enum HttpServiceResolution {
    /**
     * Service handler was successfully resolved.
     */
    RESOLVED,

    /**
     * Declared handler class cannot be found in the parsed sources.
     */
    MISSING_HANDLER_CLASS,

    /**
     * Handler class exists but the declared method is missing.
     */
    MISSING_HANDLER_METHOD
}
