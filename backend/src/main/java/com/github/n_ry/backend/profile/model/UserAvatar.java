package com.github.n_ry.backend.profile.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** アイコンの画像（PNG）。ユーザーを読み込むたびに画像まで読まないよう、users とは別の表にする */
@Entity
@Getter
@Table(name = "user_avatars")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserAvatar {
    @Id
    private Long userId;

    @Column(nullable = false)
    private byte[] image;

    public UserAvatar(Long userId, byte[] image) {
        this.userId = userId;
        this.image = image;
    }
}
