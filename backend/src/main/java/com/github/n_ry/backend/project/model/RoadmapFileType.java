package com.github.n_ry.backend.project.model;

import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;

/**
 * タスクの成果物やスクリプトの入力に求める、ファイルの条件。小文字に揃え、空の値と重複は取り除く。
 *
 * @param tags       すべて付いている必要があるタグ
 * @param extensions いずれかに当てはまる必要がある拡張子。先頭の点は付けない。空なら、どの拡張子でもよい
 */
public record RoadmapFileType(List<String> tags, List<String> extensions) {
    private static final int MAX_TAGS = 10;
    private static final int MAX_TAG_LENGTH = 50;
    private static final int MAX_EXTENSIONS = 20;

    public RoadmapFileType {
        tags = normalize(tags, tag -> tag);
        extensions = normalize(extensions, extension -> extension.replaceFirst("^\\.", ""));
    }

    private static List<String> normalize(List<String> values, UnaryOperator<String> convert) {
        return values == null ? List.of() : values.stream()
                .filter(value -> value != null && !value.isBlank())
                .map(value -> convert.apply(value.strip().toLowerCase(Locale.ROOT)))
                .distinct()
                .toList();
    }

    /** アップロードではタグをカンマ区切りで受け取るため、カンマを含むタグはファイルに付けられない */
    public boolean isValid() {
        return tags.size() <= MAX_TAGS
                && tags.stream().allMatch(tag -> tag.length() <= MAX_TAG_LENGTH && !tag.contains(","))
                && extensions.size() <= MAX_EXTENSIONS
                && extensions.stream().allMatch(extension -> extension.matches("[a-z0-9]{1,20}"));
    }

    /** ファイルのタグは、入力したままの大文字・小文字で保存されている */
    public List<String> findMissingTags(List<String> fileTags) {
        return tags.stream()
                .filter(tag -> fileTags == null || fileTags.stream().noneMatch(tag::equalsIgnoreCase))
                .toList();
    }

    public boolean allowsExtensionOf(String fileName) {
        String extension = fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        return extensions.isEmpty() || fileName.contains(".") && extensions.contains(extension);
    }

    /** other の条件を満たすファイルが、必ずこの条件も満たすか */
    public boolean covers(RoadmapFileType other) {
        return other.tags.containsAll(tags)
                && (extensions.isEmpty() || !other.extensions.isEmpty() && extensions.containsAll(other.extensions));
    }
}
