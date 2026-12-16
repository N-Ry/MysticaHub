package com.github.n_ry.backend.storage.dto;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public record FileFilterDto(
        String tags,
        Long projectId,
        String version,  // "LATEST" or "ALL"
        String uploader  // ユーザーネーム
) {
    public List<String> getTagList() {
        if (tags == null || tags.isBlank()) {
            return Collections.emptyList();
        }
        return Arrays.stream(tags.split(","))
                .map(String::trim)
                .filter(tag -> !tag.isEmpty())
                .toList();
    }
}
