package com.codeatlas.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;

import static org.assertj.core.api.Assertions.assertThat;

class RefreshCookieServiceSecurityTest {

    @Test
    @DisplayName("Refresh cookie should be Secure, HttpOnly, and have Lax SameSite by default")
    void shouldCreateSecureHttpOnlyLaxCookie() {
        RefreshCookieService service = new RefreshCookieService(
                "test_cookie",
                true,   // secure
                "Lax",  // sameSite
                "/api/v1/auth",
                604800000
        );

        ResponseCookie cookie = service.createRefreshCookie("raw-token");

        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.isSecure()).isTrue();
        assertThat(cookie.getSameSite()).isEqualTo("Lax");
        assertThat(cookie.getPath()).isEqualTo("/api/v1/auth");
    }

    @Test
    @DisplayName("Refresh cookie should support disabling Secure for local development")
    void shouldAllowDisablingSecure() {
        RefreshCookieService service = new RefreshCookieService(
                "test_cookie",
                false,  // secure = false
                "Lax",
                "/api/v1/auth",
                604800000
        );

        ResponseCookie cookie = service.createRefreshCookie("raw-token");
        assertThat(cookie.isSecure()).isFalse();
    }
}
