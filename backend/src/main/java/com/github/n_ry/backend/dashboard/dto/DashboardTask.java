package com.github.n_ry.backend.dashboard.dto;

/** ログイン中の利用者の対応を待っているもの */
public record DashboardTask(Type type, long count) {
    public enum Type {
        RETURNED_CHANGE,
        FAILED_OVERRIDE,
        REVIEW_CHANGE,
        MERGE_CHANGE,
        REVIEW_OVERRIDE,
        APPLY_OVERRIDE,
        PENDING_USER
    }
}
