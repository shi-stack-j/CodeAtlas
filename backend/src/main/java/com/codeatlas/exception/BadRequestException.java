package com.codeatlas.exception;

/**
 * Thrown when a client supplies an invalid request parameter or disallowed target.
 */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
