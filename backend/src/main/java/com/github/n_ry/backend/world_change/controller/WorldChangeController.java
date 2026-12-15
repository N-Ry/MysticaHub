package com.github.n_ry.backend.world_change.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskRunner;
import com.github.n_ry.backend.world_change.dto.ChangeOverview;
import com.github.n_ry.backend.world_change.dto.CreateChangeRequest;
import com.github.n_ry.backend.world_change.service.WorldChangeService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * 申請はログインしていれば誰でも、承認は Moderator 以上、反映と取り消しは Admin のみ（SecurityConfig で制限）。
 * 時間のかかる処理は開始だけして 202 を返し、結果は一覧の lastResult で分かる。
 */
@RestController
@RequestMapping("/api/server/changes")
public class WorldChangeController {
    private final WorldChangeService changeService;
    private final WorldTaskRunner runner;

    public WorldChangeController(WorldChangeService changeService, WorldTaskRunner runner) {
        this.changeService = changeService;
        this.runner = runner;
    }

    public record SubmitRequest(String comment) {}

    public record ReviewRequest(boolean approve, String comment) {}

    public record MergeRequest(List<Long> ids) {}

    @GetMapping
    public ChangeOverview getChanges(@AuthenticationPrincipal SecurityUser user) {
        return new ChangeOverview(changeService.list(user), runner.getLastResult());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> create(
            @RequestBody CreateChangeRequest request, @AuthenticationPrincipal SecurityUser user
    ) {
        return Map.of("id", changeService.create(request, user));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable long id, @AuthenticationPrincipal SecurityUser user) throws IOException {
        changeService.cancel(id, user);
    }

    @PostMapping("/{id}/snapshot")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void startSnapshot(@PathVariable long id, @AuthenticationPrincipal SecurityUser user) throws IOException {
        changeService.startSnapshot(id, user);
    }

    @GetMapping("/{id}/snapshot")
    public ResponseEntity<Resource> downloadSnapshot(
            @PathVariable long id, @AuthenticationPrincipal SecurityUser user
    ) throws IOException {
        Path file = changeService.getSnapshot(id, user);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"mystica-" + id + ".zip\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(new FileSystemResource(file));
    }

    // 1 ファイルずつ本文で受け取り、メモリに載せずに保存する
    @PutMapping("/{id}/regions/{kind}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void uploadRegion(
            @PathVariable long id,
            @PathVariable String kind,
            @RequestParam int x,
            @RequestParam int z,
            HttpServletRequest request,
            @AuthenticationPrincipal SecurityUser user
    ) throws IOException {
        changeService.saveRegion(id, kind, x, z, request.getInputStream(), user);
    }

    @DeleteMapping("/{id}/regions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clearUpload(@PathVariable long id, @AuthenticationPrincipal SecurityUser user) throws IOException {
        changeService.clearUpload(id, user);
    }

    @PostMapping("/{id}/images")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void uploadImage(
            @PathVariable long id,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal SecurityUser user
    ) throws IOException {
        changeService.addImage(id, file.getBytes(), user);
    }

    @GetMapping("/{id}/images/{name}")
    public ResponseEntity<Resource> getImage(@PathVariable long id, @PathVariable String name) throws IOException {
        Resource image = new FileSystemResource(changeService.getImage(id, name));
        return ResponseEntity.ok()
                .contentType(MediaTypeFactory.getMediaType(name).orElse(MediaType.APPLICATION_OCTET_STREAM))
                .body(image);
    }

    @GetMapping("/{id}/preview/{name}")
    public ResponseEntity<Resource> getPreview(@PathVariable long id, @PathVariable String name) throws IOException {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .body(new FileSystemResource(changeService.getPreview(id, name)));
    }

    @PostMapping("/{id}/submit")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void submit(
            @PathVariable long id, @RequestBody SubmitRequest request, @AuthenticationPrincipal SecurityUser user
    ) throws IOException {
        changeService.submit(id, request.comment(), user);
    }

    @PostMapping("/{id}/check")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void recheck(@PathVariable long id) throws IOException {
        changeService.startConflictCheck(id);
    }

    @PostMapping("/{id}/review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void review(
            @PathVariable long id, @RequestBody ReviewRequest request, @AuthenticationPrincipal SecurityUser user
    ) throws IOException {
        changeService.review(id, request.approve(), request.comment(), user);
    }

    @PostMapping("/merge")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void merge(@RequestBody MergeRequest request) throws IOException {
        changeService.startMerge(request.ids());
    }

    @PostMapping("/{id}/revert")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void revert(@PathVariable long id) throws IOException {
        changeService.startRevert(id);
    }
}
