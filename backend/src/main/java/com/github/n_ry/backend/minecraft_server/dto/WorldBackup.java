package com.github.n_ry.backend.minecraft_server.dto;

import java.time.Instant;

/**
 * @param minecraftVersion バックアップしたワールドを最後に保存した Minecraft のバージョン。読めなければ null
 * @param dataVersion      そのデータの版（新しいほど大きい）。読めなければ null
 */
public record WorldBackup(String name, Type type, Instant createdAt, long size, String minecraftVersion,
                          Integer dataVersion) {
    public enum Type {
        MANUAL,
        AUTO,
        /** 復元の直前に自動で残す退避用 */
        BEFORE_RESTORE,
        /** 全上書きの直前に必ず残す退避用。自動では消さない */
        BEFORE_OVERRIDE,
        /** Minecraft のバージョンを切り替える直前に必ず残す。前のバージョンに戻すときに使うため、自動では消さない */
        BEFORE_VERSION_CHANGE
    }
}
