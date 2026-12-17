package com.github.n_ry.backend.project.dto;

import com.github.n_ry.backend.project.model.RoadmapFileType;

import java.util.List;

/**
 * スクリプトとマイルストーンの入力。
 *
 * @param id    新しく足す入力では null
 * @param count 必要なファイルの数。可変なら null
 */
public record RoadmapInputRequest(Long id, String name, List<String> tags, List<String> extensions, Integer count) {
    private static final int MAX_NAME_LENGTH = 50;
    private static final int MAX_COUNT = 100;

    public RoadmapFileType fileType() {
        return new RoadmapFileType(tags, extensions);
    }

    public boolean isValid() {
        return name != null && !name.isBlank() && name.strip().length() <= MAX_NAME_LENGTH
                && (count == null || count >= 1 && count <= MAX_COUNT)
                && fileType().isValid();
    }
}
