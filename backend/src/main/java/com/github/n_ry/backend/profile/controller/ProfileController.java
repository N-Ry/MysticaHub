package com.github.n_ry.backend.profile.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.profile.dto.ProfileRequest;
import com.github.n_ry.backend.profile.dto.ProfileResponse;
import com.github.n_ry.backend.profile.service.ProfileService;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;

/** 閲覧は全ログインユーザー、変更は自分の分だけ。ユーザーネームは 3 文字以上なので、me とは重ならない */
@RestController
@RequestMapping("/api/profiles")
public class ProfileController {
    public record AvatarResponse(String avatarUrl) {}

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping("/{username}")
    public ResponseEntity<ProfileResponse> getProfile(
            @PathVariable String username, @AuthenticationPrincipal SecurityUser currentUser
    ) {
        return ResponseEntity.of(profileService.find(username, currentUser));
    }

    @GetMapping("/{username}/avatar")
    public ResponseEntity<byte[]> getAvatar(
            @PathVariable String username, @AuthenticationPrincipal SecurityUser currentUser
    ) {
        return profileService.findAvatar(username, currentUser)
                .map(image -> ResponseEntity.ok()
                        .contentType(MediaType.IMAGE_PNG)
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePrivate())
                        .body(image))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/me/avatar")
    public AvatarResponse updateAvatar(
            @RequestPart("file") MultipartFile file, @AuthenticationPrincipal SecurityUser currentUser
    ) throws IOException {
        return new AvatarResponse(profileService.updateAvatar(file.getBytes(), currentUser));
    }

    @DeleteMapping("/me/avatar")
    public ResponseEntity<Void> deleteAvatar(@AuthenticationPrincipal SecurityUser currentUser) {
        profileService.deleteAvatar(currentUser);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/me")
    public ResponseEntity<Void> updateProfile(
            @RequestBody ProfileRequest request, @AuthenticationPrincipal SecurityUser currentUser
    ) {
        profileService.update(request, currentUser);
        return ResponseEntity.noContent().build();
    }
}
