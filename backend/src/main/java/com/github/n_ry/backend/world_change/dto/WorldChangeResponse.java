package com.github.n_ry.backend.world_change.dto;

import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.world_change.model.ChunkArea;
import com.github.n_ry.backend.world_change.model.WorldChange;
import com.github.n_ry.backend.world_change.model.WorldChange.Dimension;
import com.github.n_ry.backend.world_change.model.WorldChange.Status;

import java.time.Instant;
import java.util.List;

/** 範囲はブロック座標（両端を含む） */
public record WorldChangeResponse(
        Long id,
        String title,
        Dimension dimension,
        int minX,
        int minZ,
        int maxX,
        int maxZ,
        Status status,
        String author,
        String authorUsername,
        String reviewer,
        String comment,
        String reviewComment,
        int changedChunks,
        int changedBlocks,
        int commandBlocks,
        int outsideChunks,
        int conflictChunks,
        List<String> images,
        boolean hasPreview,
        Instant createdAt,
        Instant snapshotAt,
        Instant submittedAt,
        Instant reviewedAt,
        Instant mergedAt,
        Abilities can
) {
    /** ログイン中の利用者が、今できる操作 */
    public record Abilities(
            boolean edit,
            boolean download,
            boolean review,
            boolean recheck,
            boolean cancel,
            boolean merge,
            boolean revert
    ) {}

    public static WorldChangeResponse from(WorldChange change, List<String> images, boolean hasPreview, Abilities can) {
        ChunkArea area = change.getArea();
        User reviewer = change.getReviewer();
        String conflicts = change.getConflicts();

        return new WorldChangeResponse(
                change.getId(),
                change.getTitle(),
                change.getDimension(),
                area.minX() * 16,
                area.minZ() * 16,
                area.maxX() * 16 + 15,
                area.maxZ() * 16 + 15,
                change.getStatus(),
                change.getAuthor().getDisplayName(),
                change.getAuthor().getUsername(),
                reviewer == null ? null : reviewer.getDisplayName(),
                change.getComment(),
                change.getReviewComment(),
                change.getChangedChunks(),
                change.getChangedBlocks(),
                change.getCommandBlocks(),
                change.getOutsideChunks(),
                conflicts.isEmpty() ? 0 : conflicts.split(",").length,
                images,
                hasPreview,
                change.getCreatedAt(),
                change.getSnapshotAt(),
                change.getSubmittedAt(),
                change.getReviewedAt(),
                change.getMergedAt(),
                can
        );
    }
}
