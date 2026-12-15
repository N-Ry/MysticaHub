package com.github.n_ry.backend.user.controller;

import com.github.n_ry.backend.auth.dto.UserResponse;
import com.github.n_ry.backend.user.service.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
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
    public Page<UserResponse> getUsers(@PageableDefault(sort = "id") Pageable pageable) {
        return userService.findUsers(pageable);
    }
}
