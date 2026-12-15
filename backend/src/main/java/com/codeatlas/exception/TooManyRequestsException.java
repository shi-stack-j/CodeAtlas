package com.codeatlas.exception;

/**
 * Thrown when OTP daily limits, resend cooldowns, or IP rate limits are exceeded (HTTP 429).
 */
public class TooManyRequestsException extends RuntimeException {

    public TooManyRequestsException(String message) {
        super(message);
    }
}
