package com.github.n_ry.backend.project.dto;

import java.time.Instant;

/**
 * 提出されたタスクの承認または差し戻し。
 *
 * @param comment     差し戻しでは必須
 * @param submittedAt 確認した提出の日時。確認している間に提出し直されたことを見分ける
 */
public record RoadmapReviewRequest(Boolean approved, String comment, Instant submittedAt) {
    private static final int MAX_COMMENT_LENGTH = 2000;

    public boolean isValid() {
        return approved != null
                && submittedAt != null
                && (approved || (comment != null && !comment.isBlank() && comment.length() <= MAX_COMMENT_LENGTH));
    }
}
