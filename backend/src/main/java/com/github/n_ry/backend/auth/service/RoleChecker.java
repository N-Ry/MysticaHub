package com.github.n_ry.backend.auth.service;

import com.github.n_ry.backend.auth.model.SecurityUser;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.stereotype.Component;

/** 上下関係（ADMIN > MODERATOR > GUEST）を含めた権限の判定 */
@Component
public class RoleChecker {
    private final RoleHierarchy roleHierarchy;

    public RoleChecker(RoleHierarchy roleHierarchy) {
        this.roleHierarchy = roleHierarchy;
    }

    public boolean hasRole(SecurityUser user, String role) {
        return roleHierarchy.getReachableGrantedAuthorities(user.getAuthorities()).stream()
                .anyMatch(authority -> ("ROLE_" + role).equals(authority.getAuthority()));
    }
}
