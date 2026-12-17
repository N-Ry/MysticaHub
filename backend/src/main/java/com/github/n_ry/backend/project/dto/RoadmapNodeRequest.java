package com.github.n_ry.backend.project.dto;

import com.github.n_ry.backend.project.model.RoadmapFileType;
import com.github.n_ry.backend.project.model.RoadmapNode.Type;
import com.github.n_ry.backend.project.service.RoadmapScript;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * 追加と更新で共通。
 *
 * @param type              追加でのみ使う。後から変えることはできない
 * @param requiredTags      タスク以外では空にする
 * @param allowedExtensions タスク以外では空にする
 * @param script            スクリプトでだけ使う
 * @param inputs            スクリプトでは 1 つ以上必要。マイルストーンでは無くてもよい。ほかでは空にする
 * @param position          追加でのみ使う。以後の移動は、まとめて別に受け取る
 * @param assigneeIds       タスク以外では空にする
 * @param version           更新でのみ使う。編集を始めたときの値
 */
public record RoadmapNodeRequest(
        Type type,
        String title,
        String description,
        LocalDate dueDate,
        List<Long> assigneeIds,
        List<String> requiredTags,
        List<String> allowedExtensions,
        RoadmapScript script,
        List<RoadmapInputRequest> inputs,
        RoadmapPosition position,
        Long version
) {
    private static final int MAX_TITLE_LENGTH = 100;
    private static final int MAX_DESCRIPTION_LENGTH = 2000;
    private static final int MAX_INPUTS = 10;

    public RoadmapNodeRequest {
        assigneeIds = assigneeIds == null
                ? List.of() : assigneeIds.stream().filter(Objects::nonNull).distinct().toList();
        inputs = inputs == null ? List.of() : inputs;
    }

    /** 成果物のファイルに求める条件 */
    public RoadmapFileType fileType() {
        return new RoadmapFileType(requiredTags, allowedExtensions);
    }

    private boolean hasValidInputs(Type actualType) {
        List<Long> ids = inputs.stream()
                .filter(Objects::nonNull).map(RoadmapInputRequest::id).filter(Objects::nonNull).toList();
        boolean suitable = switch (actualType) {
            case SCRIPT -> !inputs.isEmpty();
            case MILESTONE -> true;
            case TASK, EVENT -> inputs.isEmpty();
        };
        return suitable
                && inputs.size() <= MAX_INPUTS
                && inputs.stream().allMatch(input -> input != null && input.isValid())
                && ids.size() == ids.stream().distinct().count();
    }

    public boolean isValid(Type actualType) {
        return title != null && !title.isBlank() && title.strip().length() <= MAX_TITLE_LENGTH
                && (description == null || description.length() <= MAX_DESCRIPTION_LENGTH)
                && (actualType == Type.TASK || assigneeIds.isEmpty()
                        && fileType().tags().isEmpty() && fileType().extensions().isEmpty())
                && (actualType == Type.SCRIPT) == (script != null)
                && fileType().isValid()
                && hasValidInputs(actualType);
    }
}
