package com.github.n_ry.backend.user.controller;

import com.github.n_ry.backend.auth.dto.UserResponse;
import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.user.service.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user")
public class UserController {
    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/list")
    public Page<UserResponse> getUsers(@PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return userService.findUsers(pageable);
    }

    @PostMapping("/{id}/enable")
    public UserResponse enable(@PathVariable Long id) {
        return userService.enable(id);
    }

    @PostMapping("/{id}/lock")
    public UserResponse lock(@PathVariable Long id, @AuthenticationPrincipal SecurityUser currentUser) {
        return userService.lock(id, currentUser.getUser());
    }

    @PostMapping("/{id}/unlock")
    public UserResponse unlock(@PathVariable Long id) {
        return userService.unlock(id);
    }
}
