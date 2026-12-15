package com.github.n_ry.backend.user.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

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

    @Column(nullable = false)
    private String username;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String password;

    @Column(nullable = false)
    private boolean enabled = false;

    @Column(nullable = false)
    private boolean locked = false;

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

    protected User() {}

    public User(
            String email,
            String password,
            String username,
            List<Role> roles
    ) {
        this.email = email;
        this.password = password;
        this.username = username;
        this.roles = roles;
    }

    @PrePersist
    public void onCreate(){
        createdAt = LocalDateTime.now(ZoneOffset.UTC);
    }
}
