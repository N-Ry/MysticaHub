package com.github.n_ry.backend.minecraft_server.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.minecraft_server.dto.PluginOverview;
import com.github.n_ry.backend.minecraft_server.service.PluginService;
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

/** プラグインはサーバー上で任意のコードを実行できるため、変更は Admin のみ。ダウンロードは Moderator 以上（SecurityConfig で制限） */
@RestController
@RequestMapping("/api/server/plugins")
public class PluginController {
    private final PluginService pluginService;
    private final RoleChecker roles;

    public PluginController(PluginService pluginService, RoleChecker roles) {
        this.pluginService = pluginService;
        this.roles = roles;
    }

    @GetMapping
    public PluginOverview getPlugins(@AuthenticationPrincipal SecurityUser user) throws IOException {
        return pluginService.overview(roles.hasRole(user, "MODERATOR"), roles.hasRole(user, "ADMIN"));
    }

    @GetMapping("/{file}/file")
    public ResponseEntity<Resource> download(@PathVariable String file) throws IOException {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file, StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(new FileSystemResource(pluginService.find(file)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void add(@RequestParam("file") MultipartFile file) throws IOException {
        pluginService.add(file);
    }

    @DeleteMapping("/{file}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String file, @RequestParam(defaultValue = "false") boolean withData) throws IOException {
        pluginService.delete(file, withData);
    }
}
