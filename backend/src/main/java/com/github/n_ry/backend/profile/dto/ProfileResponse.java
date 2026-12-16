package com.github.n_ry.backend.profile.dto;

import com.github.n_ry.backend.storage.dto.FileResponse;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.world_change.model.WorldChange;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

/** 全ログインユーザーに見せる情報。最終ログインやロックの状態は含めない */
public record ProfileResponse(
        String displayName,
        String username,
        String address,
        String avatarUrl,
        String role,
        Instant createdAt,
        String bio,
        String minecraftName,
        List<String> links,
        String email,           // 本人以外には、公開している場合だけ入れる
        boolean emailPublic,
        boolean own,
        Stats stats,
        List<FileResponse> files,
        List<Change> changes
) {
    /** 誰が見ても同じ数になる。非公開ファイルは、存在を知られないように数えない */
    public record Stats(long publicFiles, long mergedChanges, long changedBlocks) {}

    public record Change(
            Long id,
            String title,
            WorldChange.Dimension dimension,
            WorldChange.Status status,
            Instant createdAt,
            Instant reviewedAt
    ) {
        public static Change from(WorldChange change) {
            return new Change(
                    change.getId(),
                    change.getTitle(),
                    change.getDimension(),
                    change.getStatus(),
                    change.getCreatedAt(),
                    change.getReviewedAt()
            );
        }
    }

    public static ProfileResponse from(
            User user, boolean own, Stats stats, List<FileResponse> files, List<Change> changes
    ) {
        return new ProfileResponse(
                user.getDisplayName(),
                user.getUsername(),
                user.getAddress(),
                user.getAvatarUrl(),
                user.getRoles().getFirst().getDisplayName(),
                user.getCreatedAt() == null ? null : user.getCreatedAt().toInstant(ZoneOffset.UTC),
                user.getBio(),
                user.getMinecraftName(),
                user.getLinks() == null ? List.of() : user.getLinks().lines().toList(),
                own || user.isEmailPublic() ? user.getEmail() : null,
                user.isEmailPublic(),
                own,
                stats,
                files,
                changes
        );
    }
}
