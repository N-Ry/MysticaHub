package com.github.n_ry.backend.user.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Entity
@Getter
@Setter
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // The column keeps its old name, because ddl-auto=update cannot rename columns
    @Column(name = "username", nullable = false)
    private String displayName;

    @Column(nullable = false, unique = true)
    private String email;

    // Part of the address before "@". Cannot be changed once set.
    // Null only for accounts registered before usernames existed, until they create one
    @Column(name = "handle", unique = true, length = 30)
    private String username;

    @Column(nullable = false)
    private String password;

    @Column(nullable = false)
    private boolean enabled = false;

    @Column(nullable = false)
    private boolean locked = false;

    // 登録を却下したか。既存の行にも値が入るよう、DB 側の初期値を付ける
    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean rejected = false;

    @ManyToMany(fetch=FetchType.EAGER)
    @JoinTable(
            name = "user_roles",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id")
    )
    private List<Role> roles;

    // Both are in UTC
    private LocalDateTime createdAt;
    private LocalDateTime lastLoginAt;

    @Column(length = 200)
    private String bio;

    // 自己申告。本人のものかは確認していない
    @Column(length = 16)
    private String minecraftName;

    // 登録メールアドレスをほかの利用者にも見せるか。既存の行にも値が入るよう、DB 側の初期値を付ける
    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean emailPublic = false;

    // 改行区切り
    @Column(columnDefinition = "text")
    private String links;

    // アイコンを変更した日時（エポックミリ秒）。画像は user_avatars にあり、設定していなければ null
    private Long avatarVersion;

    protected User() {}

    public User(
            String email,
            String password,
            String displayName,
            List<Role> roles
    ) {
        this.email = email;
        this.password = password;
        this.displayName = displayName;
        this.roles = roles;
    }

    public String getAddress() {
        return username == null ? null : username + Username.DOMAIN;
    }

    /** 変更するたびに URL も変わるため、ブラウザに長くキャッシュさせられる */
    public String getAvatarUrl() {
        return username == null || avatarVersion == null ? null
                : "/api/profiles/" + username + "/avatar?v=" + avatarVersion;
    }

    @PrePersist
    public void onCreate(){
        createdAt = LocalDateTime.now(ZoneOffset.UTC);
    }
}
