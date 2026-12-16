package com.github.n_ry.backend.profile.repository;

import com.github.n_ry.backend.profile.model.UserAvatar;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAvatarRepository extends JpaRepository<UserAvatar, Long> {
}
