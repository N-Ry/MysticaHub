package com.github.n_ry.backend.user.repository;

import com.github.n_ry.backend.user.model.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    Optional<User> findByUsername(String username);

    List<User> findByEnabledTrueAndLockedFalse();

    /** 空文字の条件では絞り込まない。keyword は小文字、status は pending / enabled / locked、role はロール名 */
    @Query("""
            select u from User u
            where (locate(:keyword, lower(u.displayName)) > 0
                or locate(:keyword, u.username) > 0
                or locate(:keyword, lower(u.email)) > 0)
            and (:status = ''
                or (:status = 'locked' and u.locked = true)
                or (:status = 'enabled' and u.locked = false and u.enabled = true)
                or (:status = 'pending' and u.locked = false and u.enabled = false))
            and (:role = '' or exists (select r.id from u.roles r where r.name = :role))
            """)
    Page<User> search(String keyword, String status, String role, Pageable pageable);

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
    @Query("""
            update User u set u.bio = :bio, u.minecraftName = :minecraftName, u.links = :links,
                u.emailPublic = :emailPublic
            where u.id = :id
            """)
    int updateProfile(Long id, String bio, String minecraftName, String links, boolean emailPublic);

    @Modifying(clearAutomatically = true)
    @Query("update User u set u.avatarVersion = :version where u.id = :id")
    int updateAvatarVersion(Long id, Long version);

    @Modifying(clearAutomatically = true)
    @Query("update User u set u.enabled = true where u.id = :id")
    int enable(Long id);

    @Modifying(clearAutomatically = true)
    @Query("update User u set u.locked = :locked where u.id = :id")
    int updateLocked(Long id, boolean locked);
}
