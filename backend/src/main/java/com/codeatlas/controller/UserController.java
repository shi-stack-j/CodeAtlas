package com.codeatlas.controller;

import com.codeatlas.dto.ChangePasswordRequest;
import com.codeatlas.dto.MessageResponse;
import com.codeatlas.dto.RecoveryCodesResponse;
import com.codeatlas.dto.TotpActionAuthRequest;
import com.codeatlas.dto.TotpActivationResponse;
import com.codeatlas.dto.TotpSetupResponse;
import com.codeatlas.dto.TotpStatusResponse;
import com.codeatlas.dto.UpdateProfileRequest;
import com.codeatlas.dto.UserResponse;
import com.codeatlas.dto.VerifyTotpCodeRequest;
import com.codeatlas.exception.UnauthorizedException;
import com.codeatlas.service.RefreshCookieService;
import com.codeatlas.service.TotpAccountService;
import com.codeatlas.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * Exposes authenticated user profile, password management, and Google Authenticator
 * endpoints derived exclusively from the verified JWT principal.
 */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;
    private final TotpAccountService totpAccountService;
    private final RefreshCookieService refreshCookieService;

    public UserController(
            UserService userService,
            TotpAccountService totpAccountService,
            RefreshCookieService refreshCookieService
    ) {
        this.userService = userService;
        this.totpAccountService = totpAccountService;
        this.refreshCookieService = refreshCookieService;
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> getCurrentUser(Authentication authentication) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(userService.getCurrentUser(userId));
    }

    @PatchMapping("/me")
    public ResponseEntity<UserResponse> updateCurrentUser(
            Authentication authentication,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(userService.updateCurrentUserName(userId, request));
    }

    @PostMapping("/me/change-password")
    public ResponseEntity<MessageResponse> changePassword(
            Authentication authentication,
            @Valid @RequestBody ChangePasswordRequest request
    ) {
        UUID userId = extractUserId(authentication);
        userService.changePassword(userId, request);
        ResponseCookie clearCookie = refreshCookieService.clearRefreshCookie();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, clearCookie.toString())
                .body(new MessageResponse("Password changed successfully. All previous sessions have been revoked."));
    }

    @GetMapping("/me/totp")
    public ResponseEntity<TotpStatusResponse> getTotpStatus(Authentication authentication) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(totpAccountService.getStatus(userId));
    }

    @PostMapping("/me/totp/setup")
    public ResponseEntity<TotpSetupResponse> beginTotpSetup(Authentication authentication) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(totpAccountService.beginSetup(userId));
    }

    @PostMapping("/me/totp/activate")
    public ResponseEntity<TotpActivationResponse> activateTotp(
            Authentication authentication,
            @Valid @RequestBody VerifyTotpCodeRequest request
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(totpAccountService.activateSetup(userId, request.code()));
    }

    @PostMapping("/me/totp/replace/setup")
    public ResponseEntity<TotpSetupResponse> beginTotpReplacement(
            Authentication authentication,
            @Valid @RequestBody TotpActionAuthRequest request
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(totpAccountService.beginReplacement(userId, request));
    }

    @PostMapping("/me/totp/replace/confirm")
    public ResponseEntity<TotpActivationResponse> confirmTotpReplacement(
            Authentication authentication,
            @Valid @RequestBody VerifyTotpCodeRequest request
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(totpAccountService.confirmReplacement(userId, request.code()));
    }

    @PostMapping("/me/totp/disable")
    public ResponseEntity<MessageResponse> disableTotp(
            Authentication authentication,
            @Valid @RequestBody TotpActionAuthRequest request
    ) {
        UUID userId = extractUserId(authentication);
        totpAccountService.disable(userId, request);
        return ResponseEntity.ok(new MessageResponse("Google Authenticator has been disabled."));
    }

    @PostMapping("/me/totp/recovery-codes/regenerate")
    public ResponseEntity<RecoveryCodesResponse> regenerateRecoveryCodes(
            Authentication authentication,
            @Valid @RequestBody TotpActionAuthRequest request
    ) {
        UUID userId = extractUserId(authentication);
        return ResponseEntity.ok(totpAccountService.regenerateRecoveryCodes(userId, request));
    }

    private UUID extractUserId(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof UUID userId)) {
            throw new UnauthorizedException("Authentication is required");
        }
        return userId;
    }
}
