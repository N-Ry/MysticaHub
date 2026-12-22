package com.github.n_ry.backend.minecraft_server.dto;

import java.util.List;

/**
 * @param serverDataVersion 今の Minecraft の本体が扱うデータの版。これより新しいバックアップは開けない。分からなければ null
 */
public record BackupOverview(
        List<WorldBackup> backups,
        Integer serverDataVersion,
        WorldOperation operation,
        WorldOperationResult lastResult,
        boolean canCreate,
        boolean canDownload,
        boolean canManage
) {}
