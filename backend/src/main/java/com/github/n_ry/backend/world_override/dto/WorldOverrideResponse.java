package com.github.n_ry.backend.world_override.dto;

import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.world_override.model.WorldOverride;

import java.time.Instant;
import java.util.List;

public record WorldOverrideResponse(
        Long id,
        String title,
        String comment,
        WorldOverride.Status status,
        String author,
        String authorUsername,
        String reviewer,
        boolean selfApproved,
        String appliedBy,
        String reviewComment,
        String errorCode,
        String errorDetail,
        long size,
        int regionFiles,
        List<String> datapacks,
        WorldVersion version,
        Instant lastPlayedAt,
        String backupName,
        Instant createdAt,
        Instant submittedAt,
        Instant reviewedAt,
        Instant appliedAt,
        Abilities can
) {
    /** ログイン中の利用者が、今できる操作 */
    public record Abilities(boolean download, boolean review, boolean cancel, boolean apply) {}

    public static WorldOverrideResponse from(WorldOverride override, Abilities can) {
        User reviewer = override.getReviewer();

        return new WorldOverrideResponse(
                override.getId(),
                override.getTitle(),
                override.getComment(),
                override.getStatus(),
                override.getAuthor().getDisplayName(),
                override.getAuthor().getUsername(),
                name(reviewer),
                reviewer != null && override.isAuthor(reviewer),
                name(override.getAppliedBy()),
                override.getReviewComment(),
                override.getErrorCode(),
                override.getErrorDetail(),
                override.getSize(),
                override.getRegionFiles(),
                override.getDatapacks().lines().toList(),
                override.getDataVersion() == null ? null
                        : new WorldVersion(override.getVersionName(), override.getDataVersion()),
                override.getLastPlayedAt(),
                override.getBackupName(),
                override.getCreatedAt(),
                override.getSubmittedAt(),
                override.getReviewedAt(),
                override.getAppliedAt(),
                can
        );
    }

    private static String name(User user) {
        return user == null ? null : user.getDisplayName();
    }
}
