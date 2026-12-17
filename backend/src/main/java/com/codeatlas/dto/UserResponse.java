package com.codeatlas.dto;

import com.codeatlas.entity.Role;
import com.codeatlas.entity.User;

import java.time.Instant;
import java.util.UUID;

/**
 * Public user representation excluding sensitive credential fields.
 */
public record UserResponse(
        UUID id,
        String name,
        String email,
        String role,
        boolean enabled,
        Instant createdAt,
        Instant updatedAt
) {
    public UserResponse(
            UUID id,
            String name,
            String email,
            Role role,
            boolean enabled,
            Instant createdAt,
            Instant updatedAt
    ) {
        this(id, name, email, role != null ? role.name() : Role.USER.name(), enabled, createdAt, updatedAt);
    }

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole().name(),
                user.isEnabled(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
