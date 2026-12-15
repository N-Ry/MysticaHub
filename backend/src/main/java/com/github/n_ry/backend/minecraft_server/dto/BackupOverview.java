package com.github.n_ry.backend.minecraft_server.dto;

import java.util.List;

public record BackupOverview(
        List<WorldBackup> backups,
        WorldOperation operation,
        WorldOperationResult lastResult,
        boolean canCreate,
        boolean canDownload,
        boolean canManage
) {}
