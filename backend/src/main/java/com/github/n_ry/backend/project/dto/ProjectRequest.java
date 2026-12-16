package com.github.n_ry.backend.project.dto;

import com.github.n_ry.backend.project.model.ProjectStatus;

import java.time.LocalDate;

/**
 * 作成と更新で共通。
 *
 * @param version 更新でのみ使う。編集を始めたときの値
 */
public record ProjectRequest(
        String name, String description, ProjectStatus status, LocalDate startDate, LocalDate dueDate, Long version
) {
    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_DESCRIPTION_LENGTH = 2000;

    public boolean isValid() {
        return name != null && !name.isBlank() && name.strip().length() <= MAX_NAME_LENGTH
                && (description == null || description.length() <= MAX_DESCRIPTION_LENGTH)
                && status != null
                && (startDate == null || dueDate == null || !dueDate.isBefore(startDate));
    }
}
