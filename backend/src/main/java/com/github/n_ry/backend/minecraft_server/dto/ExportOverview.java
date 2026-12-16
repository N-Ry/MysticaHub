package com.github.n_ry.backend.minecraft_server.dto;

import java.util.List;

public record ExportOverview(List<Dimension> dimensions, WorldOperationResult lastResult, boolean canDownload) {
    /** id は minecraft:overworld の形 */
    public record Dimension(String id, long size) {}
}
