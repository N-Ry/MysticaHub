package com.github.n_ry.backend.dashboard.dto;

import java.time.LocalDate;

/** DB から読み出した、プロジェクトのタスク 1 件分 */
public record ProjectTaskRow(
        Long projectId, String projectName, Long nodeId, String title, LocalDate dueDate, String reviewComment
) {
    public DashboardProjectTask toTask(DashboardProjectTask.Type type) {
        return new DashboardProjectTask(type, projectId, projectName, nodeId, title, dueDate);
    }
}
