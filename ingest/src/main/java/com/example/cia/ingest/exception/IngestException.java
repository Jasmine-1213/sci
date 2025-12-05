package com.example.cia.ingest.exception;

/**
 * Signals a failure while ingesting parsed artifacts into the graph database.
 */
public class IngestException extends RuntimeException {

    /**
     * Creates an exception with message only.
     *
     * @param message exception message
     */
    public IngestException(final String message) {
        super(message);
    }

    /**
     * Creates an exception with message and cause.
     *
     * @param message exception message
     * @param cause root cause
     */
    public IngestException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
