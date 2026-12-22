package com.github.n_ry.backend.minecraft_server.dto;

import java.time.Instant;

/**
 * Minecraft のデータを置いたディスクの使用状況（バイト）
 *
 * @param breakdown 用途別の内訳。まだ測っていないときと、Moderator 未満には null
 */
public record DiskUsage(long total, long used, Breakdown breakdown) {

    /**
     * 各フォルダの合計サイズ。フォルダが別のディスクにあると、合計が used を超えることがある
     *
     * @param server     Minecraft サーバーのデータ（ワールド、プラグイン、地図）と本体の jar
     * @param measuredAt 測った時刻。フォルダを全て辿るため、定期的にまとめて測っている
     */
    public record Breakdown(long server, long backups, long changes, Instant measuredAt) {}

    public DiskUsage withoutBreakdown() {
        return new DiskUsage(total, used, null);
    }
}
