package com.github.n_ry.backend.user.controller;

import com.github.n_ry.backend.user.dto.AdminUserResponse;
import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.user.dto.RoleRequest;
import com.github.n_ry.backend.user.dto.RoleResponse;
import com.github.n_ry.backend.user.service.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/user")
public class UserController {
    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/list")
    public Page<AdminUserResponse> getUsers(
            @RequestParam(defaultValue = "") String keyword,
            @RequestParam(defaultValue = "") String status,
            @RequestParam(defaultValue = "") String role,
            @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return userService.findUsers(keyword, status, role, pageable);
    }

    @GetMapping("/roles")
    public List<RoleResponse> getRoles() {
        return userService.findRoles();
    }

    @PutMapping("/{id}/role")
    public AdminUserResponse changeRole(
            @PathVariable Long id,
            @RequestBody RoleRequest request,
            @AuthenticationPrincipal SecurityUser currentUser
    ) {
        return userService.changeRole(id, request.role(), currentUser.getUser());
    }

    @PostMapping("/{id}/enable")
    public AdminUserResponse enable(@PathVariable Long id) {
        return userService.enable(id);
    }

    @PostMapping("/{id}/reject")
    public AdminUserResponse reject(@PathVariable Long id) {
        return userService.reject(id);
    }

    @PostMapping("/{id}/restore")
    public AdminUserResponse restore(@PathVariable Long id) {
        return userService.restore(id);
    }

    @PostMapping("/{id}/lock")
    public AdminUserResponse lock(@PathVariable Long id, @AuthenticationPrincipal SecurityUser currentUser) {
        return userService.lock(id, currentUser.getUser());
    }

    @PostMapping("/{id}/unlock")
    public AdminUserResponse unlock(@PathVariable Long id) {
        return userService.unlock(id);
    }
}
