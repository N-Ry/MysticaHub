package com.github.n_ry.backend.dashboard.dto;

import java.time.Instant;

/** @param id ファイルの場合はファイルの ID、それ以外は申請や提案の ID */
public record ActivityItem(Type type, Long id, String title, String actor, String actorUsername, Instant at) {
    public enum Type { FILE_UPLOADED, CHANGE_SUBMITTED, CHANGE_MERGED, WORLD_OVERRIDDEN }
}
