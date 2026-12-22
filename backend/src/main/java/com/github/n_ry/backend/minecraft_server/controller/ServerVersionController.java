package com.github.n_ry.backend.minecraft_server.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.minecraft_server.dto.ServerVersionOverview;
import com.github.n_ry.backend.minecraft_server.service.ServerVersionService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;

/** 調べるのは Moderator 以上、切り替えは Admin のみ（SecurityConfig で制限） */
@RestController
@RequestMapping("/api/server/version")
public class ServerVersionController {
    private final ServerVersionService versionService;
    private final RoleChecker roles;

    public ServerVersionController(ServerVersionService versionService, RoleChecker roles) {
        this.versionService = versionService;
        this.roles = roles;
    }

    @GetMapping
    public ServerVersionOverview overview(@AuthenticationPrincipal SecurityUser user) throws IOException {
        return versionService.overview(roles.hasRole(user, "ADMIN"));
    }

    @GetMapping("/plan")
    public ServerVersionOverview.Plan plan(@RequestParam String version) throws IOException {
        return versionService.plan(version);
    }

    @PostMapping("/switch")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void switchVersion(@RequestBody ServerVersionOverview.SwitchRequest request) throws IOException {
        versionService.startSwitch(request.version(), request.pluginVersionIds());
    }

    @PostMapping("/rollback")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void rollback() throws IOException {
        versionService.startRollback();
    }

    @DeleteMapping("/jars/{file}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteJar(@PathVariable String file) throws IOException {
        versionService.deleteJar(file);
    }
}
