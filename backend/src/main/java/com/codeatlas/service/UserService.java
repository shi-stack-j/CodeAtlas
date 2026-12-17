package com.codeatlas.service;

import com.codeatlas.cache.AuthPrincipalCache;
import com.codeatlas.dto.ChangePasswordRequest;
import com.codeatlas.dto.UpdateProfileRequest;
import com.codeatlas.dto.UserResponse;
import com.codeatlas.entity.User;
import com.codeatlas.exception.BadRequestException;
import com.codeatlas.exception.ResourceNotFoundException;
import com.codeatlas.repository.RefreshTokenRepository;
import com.codeatlas.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Provides authenticated profile retrieval, safe profile updates, and password changes.
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthPrincipalCache authPrincipalCache;

    public UserService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            AuthPrincipalCache authPrincipalCache
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.authPrincipalCache = authPrincipalCache;
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(UUID userId) {
        return userRepository.findUserProfileById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user account was not found"));
    }

    @Transactional
    public UserResponse updateCurrentUserName(UUID userId, UpdateProfileRequest request) {
        User user = findActiveUser(userId);
        user.setName(request.name());
        User saved = userRepository.save(user);
        authPrincipalCache.evict(userId);
        return UserResponse.from(saved);
    }

    /**
     * Verifies the authenticated user's current password, enforces confirmation match,
     * updates the BCrypt password hash, and revokes all active refresh sessions.
     */
    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        User user = findActiveUser(userId);

        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new BadRequestException("Current password is incorrect");
        }

        if (!request.newPassword().equals(request.confirmNewPassword())) {
            throw new BadRequestException("New password and confirmation password do not match");
        }

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.saveAndFlush(user);

        refreshTokenRepository.revokeAllActiveByUserId(user.getId());
        authPrincipalCache.evict(user.getId());
    }

    private User findActiveUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user account was not found"));
    }
}
