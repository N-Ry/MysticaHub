package com.github.n_ry.backend.minecraft_server.dto;

import java.util.List;

public record DatapackOverview(List<Datapack> datapacks, boolean canDownload, boolean canManage) {
    /** @param name ファイル（またはフォルダ）の名前 */
    public record Datapack(String name, boolean enabled) {}
}
