package com.github.n_ry.backend.storage.dto;

import com.github.n_ry.backend.user.model.Role;
import com.github.n_ry.backend.user.model.User;

/** 絞り込みで選べる投稿者。全ログインユーザーに見せるため、プロフィールで見られる情報だけにする */
public record UploaderResponse(String username, String displayName, String role) {
    public static UploaderResponse from(User user) {
        Role role = user.getRoles().getFirst();

        return new UploaderResponse(
                user.getUsername(),
                user.getDisplayName(),
                role.getDisplayName() == null ? role.getName() : role.getDisplayName()
        );
    }
}
