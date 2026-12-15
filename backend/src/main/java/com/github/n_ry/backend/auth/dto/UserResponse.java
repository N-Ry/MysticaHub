package com.github.n_ry.backend.auth.dto;

import com.github.n_ry.backend.user.model.User;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

public record UserResponse(
        Long id,
        String email,
        String username,
        String role,
        boolean admin,
        boolean enabled,
        boolean locked,
        Instant createdAt,
        Instant lastLoginAt
) {
    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getUsername(),
                user.getRoles().getFirst().getDisplayName(),
                user.getRoles().stream().anyMatch(role -> "ADMIN".equals(role.getName())),
                user.isEnabled(),
                user.isLocked(),
                toInstant(user.getCreatedAt()),
                toInstant(user.getLastLoginAt())
        );
    }

    private static Instant toInstant(LocalDateTime utc) {
        return utc == null ? null : utc.toInstant(ZoneOffset.UTC);
    }
}
