package com.github.n_ry.backend.project.dto;

import com.github.n_ry.backend.project.model.RoadmapNode.Type;
import com.github.n_ry.backend.project.service.RoadmapScript;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * 追加と更新で共通。
 *
 * @param type         追加でのみ使う。後から変えることはできない
 * @param requiredTags タスク以外では空にする。小文字に揃え、空のタグと重複は取り除く
 * @param script       スクリプトでだけ使う
 * @param position     追加でのみ使う。以後の移動は、まとめて別に受け取る
 * @param assigneeIds  タスク以外では空にする
 * @param version      更新でのみ使う。編集を始めたときの値
 */
public record RoadmapNodeRequest(
        Type type,
        String title,
        String description,
        LocalDate dueDate,
        List<Long> assigneeIds,
        List<String> requiredTags,
        RoadmapScript script,
        RoadmapPosition position,
        Long version
) {
    private static final int MAX_TITLE_LENGTH = 100;
    private static final int MAX_DESCRIPTION_LENGTH = 2000;
    private static final int MAX_TAGS = 10;
    private static final int MAX_TAG_LENGTH = 50;

    public RoadmapNodeRequest {
        assigneeIds = assigneeIds == null
                ? List.of() : assigneeIds.stream().filter(Objects::nonNull).distinct().toList();
        requiredTags = requiredTags == null ? List.of() : requiredTags.stream()
                .filter(tag -> tag != null && !tag.isBlank())
                .map(tag -> tag.strip().toLowerCase(Locale.ROOT))
                .distinct()
                .toList();
    }

    /** アップロードではタグをカンマ区切りで受け取るため、カンマを含むタグはファイルに付けられない */
    private boolean hasValidTags() {
        return requiredTags.size() <= MAX_TAGS
                && requiredTags.stream().allMatch(tag -> tag.length() <= MAX_TAG_LENGTH && !tag.contains(","));
    }

    public boolean isValid(Type actualType) {
        return title != null && !title.isBlank() && title.strip().length() <= MAX_TITLE_LENGTH
                && (description == null || description.length() <= MAX_DESCRIPTION_LENGTH)
                && (actualType == Type.TASK || assigneeIds.isEmpty() && requiredTags.isEmpty())
                && (actualType == Type.SCRIPT) == (script != null)
                && hasValidTags();
    }
}
