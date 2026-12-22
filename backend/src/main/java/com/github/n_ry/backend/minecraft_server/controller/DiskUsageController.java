package com.github.n_ry.backend.minecraft_server.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.minecraft_server.dto.DiskUsage;
import com.github.n_ry.backend.minecraft_server.service.DiskUsageService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/** 使用率はログインした全員に、用途別の内訳はサーバーを操作できる Moderator 以上にだけ返す */
@RestController
@RequestMapping("/api/server/storage")
public class DiskUsageController {
    private final DiskUsageService service;
    private final RoleChecker roles;

    public DiskUsageController(DiskUsageService service, RoleChecker roles) {
        this.service = service;
        this.roles = roles;
    }

    @GetMapping
    public DiskUsage getUsage(@AuthenticationPrincipal SecurityUser currentUser) throws IOException {
        DiskUsage usage = service.usage();
        return roles.hasRole(currentUser, "MODERATOR") ? usage : usage.withoutBreakdown();
    }
}
