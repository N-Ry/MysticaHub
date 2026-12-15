package com.github.n_ry.backend.user.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.github.n_ry.backend.auth.dto.UserResponse;
import com.github.n_ry.backend.user.model.User;

/** 管理画面用。管理者だけが見られる登録メールアドレスを加えたもの */
public record AdminUserResponse(@JsonUnwrapped UserResponse user, String email) {
    public static AdminUserResponse from(User user) {
        return new AdminUserResponse(UserResponse.from(user), user.getEmail());
    }
}
