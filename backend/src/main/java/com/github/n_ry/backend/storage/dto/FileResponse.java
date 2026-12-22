package com.github.n_ry.backend.storage.dto;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.project.model.Project;
import com.github.n_ry.backend.storage.model.FileMetadata;
import com.github.n_ry.backend.storage.service.FileAccessPolicy;
import com.github.n_ry.backend.user.model.User;

import java.time.LocalDateTime;
import java.util.List;

/**
 * ファイル情報のレスポンス（一覧・詳細・アップロード共通）。
 * エンティティを直接返すとパスワードハッシュや Discord の URL まで含まれるため、必要な項目だけに絞る。
 */
public record FileResponse(
        Long id,
        String name,
        String mimeType,
        Long size,
        LocalDateTime uploadedAt,
        Boolean isPublic,
        Integer version,
        List<String> tags,
        String comment,
        String projectName,
        Uploader user,
        boolean editable,   // リクエストしたユーザーが編集できるか
        Integer pastVersionCount    // 一覧を版のまとまりごとにしたときの、閲覧できる過去の版の数。それ以外では null
) {
    public record Uploader(Long id, String displayName, String username, String address, String avatarUrl) {}

    public static FileResponse from(FileMetadata file, SecurityUser currentUser) {
        return from(file, currentUser, null);
    }

    public static FileResponse from(FileMetadata file, SecurityUser currentUser, Integer pastVersionCount) {
        Project project = file.getProject();
        User user = file.getUser();

        return new FileResponse(
                file.getId(),
                file.getName(),
                file.getMimeType(),
                file.getSize(),
                file.getUploadedAt(),
                file.getIsPublic(),
                file.getVersion(),
                file.getTags(),
                file.getComment(),
                project == null ? null : project.getName(),
                user == null ? null : new Uploader(
                        user.getId(), user.getDisplayName(), user.getUsername(), user.getAddress(), user.getAvatarUrl()
                ),
                FileAccessPolicy.canEdit(file, currentUser),
                pastVersionCount
        );
    }
}
