package com.codeatlas.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.core.env.Environment;
import static org.mockito.Mockito.*;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SecurityConfigStartupTest {

    private final Environment env = mock(Environment.class);
    private final String dbUrl = "jdbc:mysql://remote:3306/db?useSSL=true";

    @Test
    @DisplayName("Startup should fail if CORS_ALLOWED_ORIGINS is empty")
    void shouldFailIfAllowedOriginsEmpty() {
        SecurityConfig config = new SecurityConfig(null, null, null, Collections.emptyList(), dbUrl, true, env);
        assertThrows(IllegalStateException.class, config::validateSecurityConfiguration);
    }

    @Test
    @DisplayName("Startup should fail if CORS_ALLOWED_ORIGINS contains invalid URLs")
    void shouldFailIfAllowedOriginsInvalid() {
        SecurityConfig config = new SecurityConfig(null, null, null, List.of("not-a-url"), dbUrl, true, env);
        assertThrows(IllegalStateException.class, config::validateSecurityConfiguration);
    }

    @Test
    @DisplayName("Startup should pass if CORS_ALLOWED_ORIGINS contains valid URLs")
    void shouldPassIfAllowedOriginsValid() {
        when(env.getActiveProfiles()).thenReturn(new String[]{"test"});
        SecurityConfig config = new SecurityConfig(null, null, null, List.of("http://localhost:5173", "https://app.codeatlas.com"), dbUrl, true, env);
        assertDoesNotThrow(config::validateSecurityConfiguration);
    }

    @Test
    @DisplayName("Startup should fail if CORS_ALLOWED_ORIGINS contains wildcard in production")
    void shouldFailIfWildcardOrigin() {
        SecurityConfig config = new SecurityConfig(null, null, null, List.of("*"), dbUrl, true, env);
        assertThrows(IllegalStateException.class, config::validateSecurityConfiguration);
    }
}
