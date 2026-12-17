package com.github.n_ry.backend.auth.dto;

import com.github.n_ry.backend.user.model.User;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/** 登録メールアドレスは含めない。管理画面では AdminUserResponse を使う */
public record UserResponse(
        Long id,
        String displayName,
        String username,
        String address,
        String avatarUrl,
        String role,
        boolean admin,
        boolean enabled,
        boolean locked,
        boolean rejected,
        Instant createdAt,
        Instant lastLoginAt
) {
    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getDisplayName(),
                user.getUsername(),
                user.getAddress(),
                user.getAvatarUrl(),
                user.getRoles().getFirst().getDisplayName(),
                user.getRoles().stream().anyMatch(role -> "ADMIN".equals(role.getName())),
                user.isEnabled(),
                user.isLocked(),
                user.isRejected(),
                toInstant(user.getCreatedAt()),
                toInstant(user.getLastLoginAt())
        );
    }

    private static Instant toInstant(LocalDateTime utc) {
        return utc == null ? null : utc.toInstant(ZoneOffset.UTC);
    }
}
