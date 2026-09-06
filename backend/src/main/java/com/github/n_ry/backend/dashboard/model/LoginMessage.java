package com.github.n_ry.backend.dashboard.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(name="login_message_pool")
public class LoginMessage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 500)
    private String message;

    protected LoginMessage(){}
    public LoginMessage(String message) {
        this.message = message;
    }
}
