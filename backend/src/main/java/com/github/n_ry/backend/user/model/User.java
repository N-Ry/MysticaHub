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

    @PrePersist
    public void onCreate(){
        createdAt = LocalDateTime.now(ZoneOffset.UTC);
    }
}
