package com.github.n_ry.backend.minecraft_server.controller;

import com.github.n_ry.backend.minecraft_server.service.MinecraftFileService;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/server/files")
public class MinecraftFileController {
    private final MinecraftFileService fileService;

    public MinecraftFileController(MinecraftFileService fileService) {
        this.fileService = fileService;
    }

    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> listFiles(
            @RequestParam(defaultValue = "") String path
    ) throws IOException {
        return ResponseEntity.ok(fileService.getFilesList(path));
    }


    @GetMapping("/content")
    public ResponseEntity<Map<String, String>> readFileContent(
            @RequestParam String path
    ) throws IOException {
        return ResponseEntity.ok(Map.of("content", fileService.readFile(path)));
    }

    // 保存
    @PutMapping("/content")
    public ResponseEntity<?> saveFileContent(
            @RequestParam String path,
            @RequestBody Map<String, String> request
    ) throws IOException {
        fileService.saveFile(path, request.get("content"));
        return ResponseEntity.ok(Map.of("message", "Saved successfully"));
    }

    // ダウンロード
    @GetMapping("/download")
    public ResponseEntity<Resource> downloadFile(
            @RequestParam String path
    ) throws IOException {
        Path filePath = fileService.getFilePath(path);
        Resource resource = new UrlResource(filePath.toUri());

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filePath.getFileName().toString() + "\"")
                .body(resource);
    }

    // アップロード
    @PostMapping("/upload")
    public ResponseEntity<?> uploadFile(
            @RequestParam(defaultValue = "") String path,
            @RequestParam("file") MultipartFile file
    ) throws IOException {
        fileService.uploadFile(path, file);
        return ResponseEntity.ok(Map.of("message", "Uploaded successfully"));
    }

    // 削除用エンドポイント
    @DeleteMapping
    public ResponseEntity<?> deleteFile(@RequestParam String path) throws IOException {
        fileService.deleteFile(path);
        return ResponseEntity.ok(Map.of("message", "Deleted successfully"));
    }
}
