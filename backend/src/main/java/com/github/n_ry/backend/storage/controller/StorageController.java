package com.github.n_ry.backend.storage.controller;

import com.github.n_ry.backend.storage.dto.FileFilterDto;
import com.github.n_ry.backend.storage.dto.FileMetadataDto;
import com.github.n_ry.backend.storage.model.FileMetadata;
import com.github.n_ry.backend.storage.repository.FileMetadataRepository;
import com.github.n_ry.backend.storage.service.StorageService;
import com.github.n_ry.backend.user.SecurityUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.FileFilter;
import java.util.List;


@RestController
@RequestMapping("/api/storage")
public class StorageController {
    private final StorageService storageService;
    private final FileMetadataRepository repository;

    public StorageController(StorageService storageService, FileMetadataRepository repository) {
        this.storageService = storageService;
        this.repository = repository;
    }

    @PostMapping("/upload")
    public ResponseEntity<FileMetadata> upload(
            @RequestPart("file") MultipartFile file,
            @RequestPart("meta") FileMetadataDto metadata,
            @AuthenticationPrincipal SecurityUser currentUser
            ) throws Exception {

        System.out.println(metadata);
        return ResponseEntity.ok(
                storageService.upload(file, metadata, currentUser)
        );
    }

    @GetMapping("/files")
    public ResponseEntity<Page<FileMetadata>> listFiles(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "") String query,
            @ModelAttribute FileFilterDto filter,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "DESC") String direction
    ) {
        return ResponseEntity.ok(
                storageService.searchFiles(
                        sortBy,
                        direction,
                        query,
                        filter,
                        page,
                        size
                )
        );
    }

    @GetMapping("/download/{id}")
    public ResponseEntity<byte[]> download(@PathVariable Long id) {
        byte[] fileData = storageService.download(id);
        FileMetadata metadata = repository.findById(id).orElseThrow();

        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + metadata.getName() + "\""
                )
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(fileData);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        try {
            storageService.delete(id);
            return ResponseEntity.noContent().build(); // 204 No Content を返す
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/suggestions")
    public ResponseEntity<List<String>> getSuggestions(@RequestParam("prefix") String prefix) {
        if (prefix == null || prefix.trim().isEmpty()) {
            return ResponseEntity.badRequest().build(); // 空の場合は 400 Bad Request
        }
        return ResponseEntity.ok(storageService.getFileNameSuggestions(prefix));
    }
}
