package com.github.n_ry.backend.project.dto;

import com.github.n_ry.backend.user.model.User;

/** 全ログインユーザーに見せるため、プロフィールで見られる情報だけにする */
public record ProjectPerson(Long id, String displayName, String username, String address, String avatarUrl) {
    public static ProjectPerson from(User user) {
        return new ProjectPerson(
                user.getId(), user.getDisplayName(), user.getUsername(), user.getAddress(), user.getAvatarUrl()
        );
    }
}
