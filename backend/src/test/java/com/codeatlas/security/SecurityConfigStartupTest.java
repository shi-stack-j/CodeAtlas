package com.codeatlas.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SecurityConfigStartupTest {

    @Test
    @DisplayName("Startup should fail if CORS_ALLOWED_ORIGINS is empty")
    void shouldFailIfAllowedOriginsEmpty() {
        SecurityConfig config = new SecurityConfig(null, null, null, Collections.emptyList());
        assertThrows(IllegalStateException.class, config::validateAllowedOrigins);
    }

    @Test
    @DisplayName("Startup should fail if CORS_ALLOWED_ORIGINS contains invalid URLs")
    void shouldFailIfAllowedOriginsInvalid() {
        SecurityConfig config = new SecurityConfig(null, null, null, List.of("not-a-url"));
        assertThrows(IllegalStateException.class, config::validateAllowedOrigins);
    }

    @Test
    @DisplayName("Startup should pass if CORS_ALLOWED_ORIGINS contains valid URLs")
    void shouldPassIfAllowedOriginsValid() {
        SecurityConfig config = new SecurityConfig(null, null, null, List.of("http://localhost:5173", "https://app.codeatlas.com"));
        assertDoesNotThrow(config::validateAllowedOrigins);
    }
}
