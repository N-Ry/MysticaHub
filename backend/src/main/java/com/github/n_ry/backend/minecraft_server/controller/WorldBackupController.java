package com.github.n_ry.backend.minecraft_server.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.minecraft_server.dto.BackupOverview;
import com.github.n_ry.backend.minecraft_server.dto.WorldBackup;
import com.github.n_ry.backend.minecraft_server.service.ServerJarStore;
import com.github.n_ry.backend.minecraft_server.service.WorldBackupService;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskRunner;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.file.Path;

/** 作成とダウンロードは Moderator 以上、復元と削除は Admin のみ（SecurityConfig で制限） */
@RestController
@RequestMapping("/api/server/backups")
public class WorldBackupController {
    private final WorldBackupService backupService;
    private final WorldTaskRunner runner;
    private final RoleChecker roles;
    private final ServerJarStore jars;

    public WorldBackupController(WorldBackupService backupService, WorldTaskRunner runner, RoleChecker roles,
                                 ServerJarStore jars) {
        this.backupService = backupService;
        this.runner = runner;
        this.roles = roles;
        this.jars = jars;
    }

    @GetMapping
    public BackupOverview getBackups(@AuthenticationPrincipal SecurityUser currentUser) throws IOException {
        return new BackupOverview(
                backupService.list(),
                jars.currentWorldVersion(),
                runner.getOperation(),
                runner.getLastResult(),
                roles.hasRole(currentUser, "MODERATOR"),
                roles.hasRole(currentUser, "MODERATOR"),
                roles.hasRole(currentUser, "ADMIN")
        );
    }

    // バックアップと復元は時間がかかるため、開始だけして結果は一覧の lastResult で返す
    @PostMapping
    public ResponseEntity<Void> createBackup() {
        backupService.startBackup(WorldBackup.Type.MANUAL);
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/{name}/file")
    public ResponseEntity<Resource> downloadBackup(@PathVariable String name) throws IOException {
        Path file = backupService.getFile(name);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.getFileName() + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(new FileSystemResource(file));
    }

    @PostMapping("/{name}/restore")
    public ResponseEntity<Void> restoreBackup(@PathVariable String name) throws IOException {
        backupService.startRestore(name);
        return ResponseEntity.accepted().build();
    }

    @DeleteMapping("/{name}")
    public ResponseEntity<Void> deleteBackup(@PathVariable String name) throws IOException {
        backupService.delete(name);
        return ResponseEntity.noContent().build();
    }
}
