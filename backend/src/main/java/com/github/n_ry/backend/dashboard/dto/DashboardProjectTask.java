package com.github.n_ry.backend.dashboard.dto;

import java.time.LocalDate;

/** ログイン中の利用者の対応を待っている、プロジェクトのタスク */
public record DashboardProjectTask(
        Type type, Long projectId, String projectName, Long nodeId, String title, LocalDate dueDate
) {
    public enum Type {
        /** 承認を待っている */
        REVIEW,
        /** 差し戻されて、まだ申請し直していない */
        RETURNED,
        /** 期日が近いか、過ぎている */
        DUE
    }
}
