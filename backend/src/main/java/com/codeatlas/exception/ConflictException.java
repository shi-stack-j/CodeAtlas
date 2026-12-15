package com.codeatlas.exception;

/**
 * Thrown when attempting to create a resource that violates a uniqueness constraint.
 */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
