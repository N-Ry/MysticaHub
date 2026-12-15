package com.github.n_ry.backend.world_override.dto;

import com.github.n_ry.backend.world_change.service.WorldSnapshot;

import java.io.IOException;
import java.util.Map;

/**
 * ワールドを保存した Minecraft の版
 *
 * @param name        「26.1.2」のような表示用の名前。記録されていなければ null
 * @param dataVersion データ形式の番号。新しい版ほど大きく、新旧はこちらで比べる
 */
public record WorldVersion(String name, int dataVersion) {
    public static WorldVersion of(Map<?, ?> levelData) throws IOException {
        String name = levelData.get("Version") instanceof Map<?, ?> version && version.get("Name") instanceof String text
                ? text : null;
        return new WorldVersion(name, WorldSnapshot.dataVersionOf(levelData));
    }
}
