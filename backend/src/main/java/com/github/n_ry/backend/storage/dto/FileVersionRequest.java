package com.github.n_ry.backend.storage.dto;

/**
 * 既存のファイルに新しい版を投稿するときの情報。
 * プロジェクト・タグ・公開設定は最新の版から引き継ぐため、ここでは受け取らない
 */
public record FileVersionRequest(
        String name,
        Integer version,
        String comment
) {
    private static final int MAX_TEXT_LENGTH = 255; // DB のカラム長
    private static final int MAX_VERSION = 999_999; // ver. 999.999

    /** 今ある版より大きいかどうかは、版の一覧を見る StorageService で確かめる */
    public boolean isValid() {
        return name != null && !name.isBlank() && name.strip().length() <= MAX_TEXT_LENGTH
                && version != null && version <= MAX_VERSION
                && (comment == null || comment.length() <= MAX_TEXT_LENGTH);
    }
}
