package com.github.n_ry.backend.project.dto;

import com.github.n_ry.backend.project.model.RoadmapNode.Type;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * 追加と更新で共通。
 *
 * @param type        追加でのみ使う。後から変えることはできない
 * @param position    追加でのみ使う。以後の移動は、まとめて別に受け取る
 * @param assigneeIds タスク以外では空にする
 * @param version     更新でのみ使う。編集を始めたときの値
 */
public record RoadmapNodeRequest(
        Type type,
        String title,
        String description,
        LocalDate dueDate,
        List<Long> assigneeIds,
        RoadmapPosition position,
        Long version
) {
    private static final int MAX_TITLE_LENGTH = 100;
    private static final int MAX_DESCRIPTION_LENGTH = 2000;

    public RoadmapNodeRequest {
        assigneeIds = assigneeIds == null
                ? List.of() : assigneeIds.stream().filter(Objects::nonNull).distinct().toList();
    }

    public boolean isValid(Type actualType) {
        return title != null && !title.isBlank() && title.strip().length() <= MAX_TITLE_LENGTH
                && (description == null || description.length() <= MAX_DESCRIPTION_LENGTH)
                && (actualType == Type.TASK || assigneeIds.isEmpty());
    }
}
