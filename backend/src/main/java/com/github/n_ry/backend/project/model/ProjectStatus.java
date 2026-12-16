package com.github.n_ry.backend.project.model;

/** 画面側で文言に変換する。追加したら utils/project.js と、i18n の projects.statuses にも足す */
public enum ProjectStatus {
    PLANNING, ACTIVE, ON_HOLD, COMPLETED, CANCELLED
}
