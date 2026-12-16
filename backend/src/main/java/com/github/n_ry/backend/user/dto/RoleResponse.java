package com.github.n_ry.backend.user.dto;

import com.github.n_ry.backend.user.model.Role;

public record RoleResponse(String name, String displayName) {
    public static RoleResponse from(Role role) {
        return new RoleResponse(role.getName(), role.getDisplayName());
    }
}
