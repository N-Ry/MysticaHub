package com.github.n_ry.backend.project.dto;

/** プロジェクトのタスクの数。マイルストーンとイベントは含まない */
public record ProjectProgress(Long projectId, long total, long done) {
    public static ProjectProgress none(Long projectId) {
        return new ProjectProgress(projectId, 0, 0);
    }
}
