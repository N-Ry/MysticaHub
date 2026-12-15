package com.github.n_ry.backend.auth.dto;

public record RegisterRequest(String email, String password, String displayName, String username) {
}
