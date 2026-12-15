package com.codeatlas.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when an upstream external API fails, times out, or enforces rate limits.
 */
public class ExternalServiceException extends RuntimeException {

    private final HttpStatus status;

    public ExternalServiceException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
