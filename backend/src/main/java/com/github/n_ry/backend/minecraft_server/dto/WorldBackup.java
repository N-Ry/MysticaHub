package com.github.n_ry.backend.minecraft_server.dto;

import java.time.Instant;

public record WorldBackup(String name, Type type, Instant createdAt, long size) {
    public enum Type {
        MANUAL,
        AUTO,
        /** 復元の直前に自動で残す退避用 */
        BEFORE_RESTORE
    }
}
