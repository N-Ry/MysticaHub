package com.github.n_ry.backend.user;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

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

    private LocalDateTime createdAt;
    private LocalDateTime lastLoginAt;

    protected User() {}

    public User(
            String email,
            String password,
            String username
    ) {
        this.email = email;
        this.password = password;
        this.username = username;
    }

    @PrePersist
    public void onCreate(){
        createdAt = LocalDateTime.now();
    }
}
