package com.github.n_ry.backend.dashboard.dto;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** DB から読み出した 1 件分 */
public record ActivityRow(Long id, String title, String actor, String actorUsername, Instant at) {
    /** files.uploaded_at はタイムゾーンを持たず、バックエンドの現地時刻で入っている */
    public ActivityRow(Long id, String title, String actor, String actorUsername, LocalDateTime at) {
        this(id, title, actor, actorUsername, at.atZone(ZoneId.systemDefault()).toInstant());
    }

    public ActivityItem toItem(ActivityItem.Type type) {
        return new ActivityItem(type, id, title, actor, actorUsername, at);
    }
}
