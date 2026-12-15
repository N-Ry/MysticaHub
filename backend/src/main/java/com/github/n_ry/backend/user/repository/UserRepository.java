package com.github.n_ry.backend.user.repository;

import com.github.n_ry.backend.user.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    Optional<User> findByUsername(String username);

    // 同時に行われた別の変更を上書きしないよう、以下は対象の列だけを更新する

    @Modifying(clearAutomatically = true)
    @Query("update User u set u.lastLoginAt = :at where u.email = :email")
    int updateLastLoginAt(String email, LocalDateTime at);

    @Modifying(clearAutomatically = true)
    @Query("update User u set u.username = :username where u.email = :email and u.username is null")
    int createUsername(String email, String username);

    @Modifying(clearAutomatically = true)
    @Query("update User u set u.displayName = :displayName where u.email = :email")
    int updateDisplayName(String email, String displayName);

    @Modifying(clearAutomatically = true)
    @Query("update User u set u.enabled = true where u.id = :id")
    int enable(Long id);

    @Modifying(clearAutomatically = true)
    @Query("update User u set u.locked = :locked where u.id = :id")
    int updateLocked(Long id, boolean locked);
}
