package com.github.n_ry.backend.storage.controller;

import com.github.n_ry.backend.storage.dto.FileFilterDto;
import com.github.n_ry.backend.storage.dto.FileMetadataDto;
import com.github.n_ry.backend.storage.dto.FileResponse;
import com.github.n_ry.backend.storage.dto.FileUpdateRequest;
import com.github.n_ry.backend.storage.dto.FileVersionRequest;
import com.github.n_ry.backend.storage.dto.FileVersionsResponse;
import com.github.n_ry.backend.storage.dto.UploaderResponse;
import com.github.n_ry.backend.storage.model.FileMetadata;
import com.github.n_ry.backend.storage.repository.FileMetadataRepository;
import com.github.n_ry.backend.storage.service.StorageService;
import com.github.n_ry.backend.auth.model.SecurityUser;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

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
    public ResponseEntity<FileResponse> upload(
            @RequestPart("file") MultipartFile file,
            @RequestPart("meta") FileMetadataDto metadata,
            @AuthenticationPrincipal SecurityUser currentUser
            ) throws Exception {

        System.out.println(metadata);
        return ResponseEntity.ok(
                FileResponse.from(storageService.upload(file, metadata, currentUser), currentUser)
        );
    }

    @GetMapping("/files")
    public ResponseEntity<Page<FileResponse>> listFiles(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "") String query,
            @ModelAttribute FileFilterDto filter,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "DESC") String direction,
            @AuthenticationPrincipal SecurityUser currentUser
    ) {
        return ResponseEntity.ok(
                storageService.searchFiles(
                        sortBy,
                        direction,
                        query,
                        filter,
                        page,
                        size,
                        currentUser
                )
        );
    }

    @GetMapping("/files/{id}")
    public ResponseEntity<FileResponse> getFile(
            @PathVariable Long id,
            @AuthenticationPrincipal SecurityUser currentUser
    ) {
        return ResponseEntity.of(storageService.findDetail(id, currentUser));
    }

    @PutMapping("/files/{id}")
    public ResponseEntity<FileResponse> updateFile(
            @PathVariable Long id,
            @RequestBody FileUpdateRequest request,
            @AuthenticationPrincipal SecurityUser currentUser
    ) {
        return ResponseEntity.ok(storageService.update(id, request, currentUser));
    }

    @GetMapping("/files/version-candidates")
    public ResponseEntity<List<FileResponse>> listVersionCandidates(
            @RequestParam String name,
            @RequestParam(required = false) Long projectId,
            @AuthenticationPrincipal SecurityUser currentUser
    ) {
        return ResponseEntity.ok(storageService.findVersionCandidates(name, projectId, currentUser));
    }

    @GetMapping("/files/{id}/versions")
    public ResponseEntity<FileVersionsResponse> listVersions(
            @PathVariable Long id,
            @AuthenticationPrincipal SecurityUser currentUser
    ) {
        return ResponseEntity.ok(storageService.findVersions(id, currentUser));
    }

    @PostMapping("/files/{id}/versions")
    public ResponseEntity<FileResponse> addVersion(
            @PathVariable Long id,
            @RequestPart("file") MultipartFile file,
            @RequestPart("meta") FileVersionRequest request,
            @AuthenticationPrincipal SecurityUser currentUser
    ) throws Exception {
        return ResponseEntity.ok(
                FileResponse.from(storageService.addVersion(id, file, request, currentUser), currentUser)
        );
    }

    @GetMapping("/download/{id}")
    public ResponseEntity<byte[]> download(
            @PathVariable Long id,
            @AuthenticationPrincipal SecurityUser currentUser
    ) {
        byte[] fileData = storageService.download(id, currentUser);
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
    public ResponseEntity<Void> delete(
            @PathVariable Long id,
            @AuthenticationPrincipal SecurityUser currentUser
    ) {
        try {
            storageService.delete(id, currentUser);
            return ResponseEntity.noContent().build(); // 204 No Content を返す
        } catch (ResponseStatusException e) {
            throw e; // 403 / 404 はそのまま返す
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/uploaders")
    public ResponseEntity<List<UploaderResponse>> listUploaders(@AuthenticationPrincipal SecurityUser currentUser) {
        return ResponseEntity.ok(storageService.findUploaders(currentUser));
    }

    @GetMapping("/suggestions")
    public ResponseEntity<List<String>> getSuggestions(
            @RequestParam("prefix") String prefix,
            @AuthenticationPrincipal SecurityUser currentUser
    ) {
        if (prefix == null || prefix.trim().isEmpty()) {
            return ResponseEntity.badRequest().build(); // 空の場合は 400 Bad Request
        }
        return ResponseEntity.ok(storageService.getFileNameSuggestions(prefix, currentUser));
    }
}
