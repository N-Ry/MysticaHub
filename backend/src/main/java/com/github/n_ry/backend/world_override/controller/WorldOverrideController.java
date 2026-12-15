package com.github.n_ry.backend.world_override.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.world_override.dto.CreateOverrideRequest;
import com.github.n_ry.backend.world_override.dto.OverrideOverview;
import com.github.n_ry.backend.world_override.service.WorldOverrideService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.Map;

/** 提案はログイン中の全員、承認と実行は Admin のみ（SecurityConfig で制限） */
@RestController
@RequestMapping("/api/server/overrides")
public class WorldOverrideController {
    private final WorldOverrideService overrideService;

    public WorldOverrideController(WorldOverrideService overrideService) {
        this.overrideService = overrideService;
    }

    public record ReviewRequest(boolean approve, String comment) {}

    /** @param acceptedDataVersion 版の違いを確認した場合の、そのとき表示していたサーバーの版 */
    public record ApplyRequest(String worldName, Integer acceptedDataVersion) {}

    @GetMapping
    public OverrideOverview getOverrides(@AuthenticationPrincipal SecurityUser user) throws IOException {
        return overrideService.getOverview(user);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> create(
            @RequestBody CreateOverrideRequest request, @AuthenticationPrincipal SecurityUser user
    ) throws IOException {
        return Map.of("id", overrideService.create(request, user));
    }

    // nginx の上限を超えないよう、分割して本文で受け取る
    @PutMapping("/{id}/file")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void upload(
            @PathVariable long id,
            @RequestParam long offset,
            HttpServletRequest request,
            @AuthenticationPrincipal SecurityUser user
    ) throws IOException {
        overrideService.upload(id, offset, request.getInputStream(), user);
    }

    @GetMapping("/{id}/file")
    public ResponseEntity<Resource> download(
            @PathVariable long id, @AuthenticationPrincipal SecurityUser user
    ) throws IOException {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"override-" + id + ".zip\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(new FileSystemResource(overrideService.getZip(id, user)));
    }

    @PostMapping("/{id}/submit")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void submit(@PathVariable long id, @AuthenticationPrincipal SecurityUser user) throws IOException {
        overrideService.submit(id, user);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable long id, @AuthenticationPrincipal SecurityUser user) throws IOException {
        overrideService.cancel(id, user);
    }

    @PostMapping("/{id}/review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void review(
            @PathVariable long id, @RequestBody ReviewRequest request, @AuthenticationPrincipal SecurityUser user
    ) throws IOException {
        overrideService.review(id, request.approve(), request.comment(), user);
    }

    @PostMapping("/{id}/apply")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void apply(
            @PathVariable long id, @RequestBody ApplyRequest request, @AuthenticationPrincipal SecurityUser user
    ) throws IOException {
        overrideService.startApply(id, request.worldName(), request.acceptedDataVersion(), user);
    }
}
