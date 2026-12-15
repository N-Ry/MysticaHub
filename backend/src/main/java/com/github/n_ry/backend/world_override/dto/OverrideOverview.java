package com.github.n_ry.backend.world_override.dto;

import com.github.n_ry.backend.minecraft_server.dto.WorldOperationResult;

import java.time.Instant;
import java.util.List;

/**
 * @param canPropose      提案は 1 人 1 件までのため、進行中のものがあると false
 * @param maxSize         送れる ZIP の大きさ（バイト）
 * @param worldName       サーバーのワールドの名前。実行前の確認で入力してもらう
 * @param serverVersion   サーバーの今のワールドの版。ワールドが無い場合や読めない場合は null
 * @param serverChangedAt サーバーの地形が最後に保存された日時。進行中の提案が無ければ null
 * @param reservations    上書きすると取り下げられる、範囲の予約や申請
 */
public record OverrideOverview(
        List<WorldOverrideResponse> overrides,
        boolean canPropose,
        long maxSize,
        String worldName,
        WorldVersion serverVersion,
        Instant serverChangedAt,
        List<Reservation> reservations,
        WorldOperationResult lastResult
) {
    public record Reservation(Long id, String title, String author) {}
}
