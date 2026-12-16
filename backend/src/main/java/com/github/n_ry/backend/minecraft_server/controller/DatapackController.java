package com.github.n_ry.backend.minecraft_server.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.minecraft_server.dto.DatapackOverview;
import com.github.n_ry.backend.minecraft_server.service.DatapackService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** サーバー上でコマンドを実行できるため、変更は Admin のみ。ダウンロードは Moderator 以上（SecurityConfig で制限） */
@RestController
@RequestMapping("/api/server/datapacks")
public class DatapackController {
    private final DatapackService datapackService;
    private final RoleChecker roles;

    public DatapackController(DatapackService datapackService, RoleChecker roles) {
        this.datapackService = datapackService;
        this.roles = roles;
    }

    @GetMapping
    public DatapackOverview getDatapacks(@AuthenticationPrincipal SecurityUser user) throws IOException {
        return new DatapackOverview(
                datapackService.list(), roles.hasRole(user, "MODERATOR"), roles.hasRole(user, "ADMIN"));
    }

    @GetMapping("/{name}/file")
    public ResponseEntity<Resource> download(@PathVariable String name, HttpServletResponse response) throws IOException {
        Path pack = datapackService.find(name);
        boolean isFolder = Files.isDirectory(pack);
        String disposition = ContentDisposition.attachment()
                .filename(isFolder ? name + ".zip" : name, StandardCharsets.UTF_8).build().toString();

        if (!isFolder) {
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .body(new FileSystemResource(pack));
        }
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, disposition);
        response.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
        datapackService.writeZip(pack, response.getOutputStream());
        return null; // 本文はすでに書き終えている
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void add(@RequestParam("file") MultipartFile file) throws IOException {
        datapackService.add(file);
    }

    public record StateRequest(boolean enabled) {}

    @PutMapping("/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setEnabled(@PathVariable String name, @RequestBody StateRequest request) throws IOException {
        datapackService.setEnabled(name, request.enabled());
    }

    @DeleteMapping("/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String name) throws IOException {
        datapackService.delete(name);
    }
}
