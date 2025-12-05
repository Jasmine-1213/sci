package com.example.cia.parser.exception;

/**
 * Signals a failure while parsing project artifacts such as Java sources or SQL files.
 */
public class ParserException extends RuntimeException {

    /**
     * Creates an exception with a message only.
     *
     * @param message detail explaining the failure
     */
    public ParserException(final String message) {
        super(message);
    }

    /**
     * Creates an exception with message and cause.
     *
     * @param message detail explaining the failure
     * @param cause root cause of the failure
     */
    public ParserException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
