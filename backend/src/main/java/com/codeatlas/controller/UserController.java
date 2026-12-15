package com.codeatlas.controller;

import com.codeatlas.dto.ChangePasswordRequest;
import com.codeatlas.dto.MessageResponse;
import com.codeatlas.dto.UpdateProfileRequest;
import com.codeatlas.dto.UserResponse;
import com.codeatlas.exception.UnauthorizedException;
import com.codeatlas.service.RefreshCookieService;
import com.codeatlas.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * Exposes authenticated user profile and password management endpoints
 * derived exclusively from the verified JWT principal.
 */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;
    private final RefreshCookieService refreshCookieService;

    public UserController(UserService userService, RefreshCookieService refreshCookieService) {
        this.userService = userService;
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

    private UUID extractUserId(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof UUID userId)) {
            throw new UnauthorizedException("Authentication is required");
        }
        return userId;
    }
}
