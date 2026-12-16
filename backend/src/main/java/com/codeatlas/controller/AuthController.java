package com.codeatlas.controller;

import com.codeatlas.dto.AuthResponse;
import com.codeatlas.dto.ForgotPasswordRequest;
import com.codeatlas.dto.ForgotPasswordTotpVerifyRequest;
import com.codeatlas.dto.LoginRequest;
import com.codeatlas.dto.MessageResponse;
import com.codeatlas.dto.OtpChallengeResponse;
import com.codeatlas.dto.PasswordResetVerificationResponse;
import com.codeatlas.dto.RegisterRequest;
import com.codeatlas.dto.ResendOtpRequest;
import com.codeatlas.dto.ResetPasswordRequest;
import com.codeatlas.dto.TotpRegistrationAuthResponse;
import com.codeatlas.dto.TotpRegistrationChallengeResponse;
import com.codeatlas.dto.VerifyOtpRequest;
import com.codeatlas.dto.VerifyTotpRegistrationRequest;
import com.codeatlas.exception.UnauthorizedException;
import com.codeatlas.service.AuthService;
import com.codeatlas.service.RefreshCookieService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Exposes Email OTP and Google Authenticator registration, password-based login,
 * dual-method password recovery, OTP resend, refresh-token rotation, and logout endpoints.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final RefreshCookieService refreshCookieService;
    private final List<String> allowedOrigins;

    public AuthController(
            AuthService authService,
            RefreshCookieService refreshCookieService,
            @Value("${app.cors.allowed-origins:http://localhost:5173}") List<String> allowedOrigins
    ) {
        this.authService = authService;
        this.refreshCookieService = refreshCookieService;
        this.allowedOrigins = allowedOrigins;
    }

    @PostMapping("/register")
    public ResponseEntity<OtpChallengeResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest
    ) {
        OtpChallengeResponse challenge = authService.requestRegistrationOtp(request, extractClientIp(httpRequest));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(challenge);
    }

    @PostMapping("/register/verify")
    public ResponseEntity<AuthResponse> verifyRegistration(
            @Valid @RequestBody VerifyOtpRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthService.TokenSession session = authService.verifyRegistrationOtp(request, extractClientIp(httpRequest));
        ResponseCookie cookie = refreshCookieService.createRefreshCookie(session.rawRefreshToken());

        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(session.authResponse());
    }

    @PostMapping("/register/totp")
    public ResponseEntity<TotpRegistrationChallengeResponse> registerWithTotp(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest
    ) {
        TotpRegistrationChallengeResponse challenge =
                authService.requestTotpRegistration(request, extractClientIp(httpRequest));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(challenge);
    }

    @PostMapping("/register/totp/verify")
    public ResponseEntity<TotpRegistrationAuthResponse> verifyTotpRegistration(
            @Valid @RequestBody VerifyTotpRegistrationRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthService.TotpRegistrationSession session =
                authService.verifyTotpRegistration(request, extractClientIp(httpRequest));
        ResponseCookie cookie = refreshCookieService.createRefreshCookie(session.rawRefreshToken());

        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(session.authResponse());
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthService.TokenSession session = authService.login(request);
        ResponseCookie cookie = refreshCookieService.createRefreshCookie(session.rawRefreshToken());

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(session.authResponse());
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<OtpChallengeResponse> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest httpRequest
    ) {
        OtpChallengeResponse challenge = authService.requestPasswordResetOtp(request, extractClientIp(httpRequest));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(challenge);
    }

    @PostMapping("/forgot-password/verify")
    public ResponseEntity<PasswordResetVerificationResponse> verifyForgotPasswordOtp(
            @Valid @RequestBody VerifyOtpRequest request,
            HttpServletRequest httpRequest
    ) {
        PasswordResetVerificationResponse response =
                authService.verifyPasswordResetOtp(request, extractClientIp(httpRequest));
        return ResponseEntity.ok(response);
    }

    @PostMapping("/forgot-password/totp/verify")
    public ResponseEntity<PasswordResetVerificationResponse> verifyForgotPasswordTotp(
            @Valid @RequestBody ForgotPasswordTotpVerifyRequest request,
            HttpServletRequest httpRequest
    ) {
        PasswordResetVerificationResponse response =
                authService.verifyPasswordResetTotp(request, extractClientIp(httpRequest));
        return ResponseEntity.ok(response);
    }

    @PostMapping("/forgot-password/reset")
    public ResponseEntity<MessageResponse> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(new MessageResponse(
                "Password reset successfully. You can now sign in with your new password."
        ));
    }

    @PostMapping("/otp/resend")
    public ResponseEntity<OtpChallengeResponse> resendOtp(
            @Valid @RequestBody ResendOtpRequest request,
            HttpServletRequest httpRequest
    ) {
        OtpChallengeResponse challenge = authService.resendOtp(request, extractClientIp(httpRequest));
        return ResponseEntity.ok(challenge);
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(HttpServletRequest request) {
        verifyOriginIfPresent(request);
        String rawToken = refreshCookieService.extractRefreshToken(request).orElse(null);
        AuthService.TokenSession session = authService.refresh(rawToken);
        ResponseCookie cookie = refreshCookieService.createRefreshCookie(session.rawRefreshToken());

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(session.authResponse());
    }

    @PostMapping("/logout")
    public ResponseEntity<MessageResponse> logout(HttpServletRequest request) {
        verifyOriginIfPresent(request);
        refreshCookieService.extractRefreshToken(request).ifPresent(authService::logout);
        ResponseCookie clearCookie = refreshCookieService.clearRefreshCookie();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, clearCookie.toString())
                .body(new MessageResponse("Logged out successfully"));
    }

    private void verifyOriginIfPresent(HttpServletRequest request) {
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin != null && !origin.isBlank() && !allowedOrigins.contains(origin)) {
            throw new UnauthorizedException("Cross-origin cookie request rejected");
        }
    }

    private static String extractClientIp(HttpServletRequest request) {
        return request != null ? request.getRemoteAddr() : "unknown";
    }
}
