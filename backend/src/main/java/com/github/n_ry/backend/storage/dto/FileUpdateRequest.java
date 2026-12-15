package com.github.n_ry.backend.storage.dto;

import java.util.List;

public record FileUpdateRequest(
        String name,
        List<String> tags,
        Integer version,
        Boolean isPublic,
        String comment
) {
    private static final int MAX_TEXT_LENGTH = 255; // DB のカラム長
    private static final int MIN_VERSION = 1000;    // ver. 1.0
    private static final int MAX_VERSION = 999_999; // ver. 999.999

    public boolean isValid() {
        return name != null && !name.isBlank() && name.strip().length() <= MAX_TEXT_LENGTH
                && version != null && version >= MIN_VERSION && version <= MAX_VERSION
                && isPublic != null
                && (comment == null || comment.length() <= MAX_TEXT_LENGTH);
    }

    /** 前後の空白・空のタグ・重複を取り除いたタグ */
    public List<String> normalizedTags() {
        if (tags == null) {
            return List.of();
        }
        return tags.stream()
                .filter(tag -> tag != null && !tag.isBlank())
                .map(String::strip)
                .distinct()
                .toList();
    }
}
