package com.codeatlas.exception;

/**
 * Thrown when server-side credential encryption configuration is missing or invalid.
 */
public class CredentialConfigurationException extends RuntimeException {
    public CredentialConfigurationException(String message) {
        super(message);
    }
}
