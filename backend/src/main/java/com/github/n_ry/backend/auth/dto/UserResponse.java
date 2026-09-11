package com.github.n_ry.backend.auth.dto;

import com.github.n_ry.backend.user.model.User;

import java.time.LocalDateTime;

public record UserResponse(
        Long id,
        String email,
        String username,
        String role,
        boolean enabled,
        boolean locked,
        LocalDateTime createdAt,
        LocalDateTime lastLoginAt
) {
    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getUsername(),
                user.getRoles().getFirst().getDisplayName(),
                user.isEnabled(),
                user.isLocked(),
                user.getCreatedAt(),
                user.getLastLoginAt()
        );
    }
}
