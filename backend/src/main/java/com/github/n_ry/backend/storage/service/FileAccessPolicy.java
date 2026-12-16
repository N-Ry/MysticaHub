package com.github.n_ry.backend.storage.service;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.storage.model.FileMetadata;
import com.github.n_ry.backend.user.model.User;

/**
 * ファイルの閲覧・編集権限の判定。
 * 一覧と検索候補は SQL で絞り込むため、閲覧条件を変えるときは
 * FileSpecification.visibleTo と FileMetadataRepository の findDistinctNamesByPrefix・findUploaders、
 * DashboardRepository の findUploads も合わせて変更する。
 */
public final class FileAccessPolicy {
    private FileAccessPolicy() {}

    /** 公開ファイルは全員、それ以外（未設定を含む）は本人と管理者のみ */
    public static boolean canView(FileMetadata file, SecurityUser currentUser) {
        return Boolean.TRUE.equals(file.getIsPublic()) || canEdit(file, currentUser);
    }

    /** 編集・削除できるのはアップロードした本人と管理者のみ */
    public static boolean canEdit(FileMetadata file, SecurityUser currentUser) {
        User uploader = file.getUser();

        return isAdmin(currentUser)
                || (uploader != null && uploader.getId().equals(currentUser.getUser().getId()));
    }

    public static boolean isAdmin(SecurityUser currentUser) {
        return currentUser.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
