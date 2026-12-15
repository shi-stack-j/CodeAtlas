package com.codeatlas.exception;

/**
 * Thrown when authentication credentials or refresh tokens are missing, invalid, expired, or revoked.
 */
public class UnauthorizedException extends RuntimeException {
    public UnauthorizedException(String message) {
        super(message);
    }
}
