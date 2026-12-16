package com.github.n_ry.backend.minecraft_server.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.minecraft_server.dto.ExportOverview;
import com.github.n_ry.backend.minecraft_server.service.WorldExportService;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskRunner;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;

/** 書き出しとダウンロードは Moderator 以上（SecurityConfig で制限） */
@RestController
@RequestMapping("/api/server/exports")
public class WorldExportController {
    private final WorldExportService exportService;
    private final WorldTaskRunner runner;
    private final RoleChecker roles;

    public WorldExportController(WorldExportService exportService, WorldTaskRunner runner, RoleChecker roles) {
        this.exportService = exportService;
        this.runner = runner;
        this.roles = roles;
    }

    @GetMapping
    public ExportOverview getOverview(@AuthenticationPrincipal SecurityUser user) throws IOException {
        return new ExportOverview(
                exportService.dimensions(), runner.getLastResult(), roles.hasRole(user, "MODERATOR"));
    }

    public record ExportRequest(Set<String> dimensions) {}

    public record ExportStarted(UUID id) {}

    // 時間がかかるため、開始だけして結果は lastResult で返す
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ExportStarted start(@RequestBody ExportRequest request) throws IOException {
        return new ExportStarted(exportService.start(request.dimensions()));
    }

    @GetMapping("/{id}/file")
    public ResponseEntity<Resource> download(@PathVariable UUID id) throws IOException {
        Path file = exportService.getFile(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(exportService.fileName(), StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(new FileSystemResource(file));
    }
}
