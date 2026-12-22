package com.github.n_ry.backend.storage.service;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.project.model.Project;
import com.github.n_ry.backend.project.model.ProjectMember;
import com.github.n_ry.backend.storage.model.FileMetadata;
import com.github.n_ry.backend.user.model.User;

import java.util.List;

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

    /**
     * 新しい版を投稿できるのは、編集できる人と、ファイルのプロジェクトの参加者（立ち上げユーザーを含む）。
     * 参加者の条件は ProjectAccessPolicy.isJoined と同じ。
     * project はファイルのプロジェクト。遅延読み込みを避けるため、読み込んだものを呼び出し側から渡す
     */
    public static boolean canAddVersion(
            FileMetadata file, Project project, List<ProjectMember> members, SecurityUser currentUser
    ) {
        Long userId = currentUser.getUser().getId();

        return canEdit(file, currentUser)
                || (project != null && (project.isOwner(userId)
                        || members.stream().anyMatch(member -> member.getUser().getId().equals(userId))));
    }

    public static boolean isAdmin(SecurityUser currentUser) {
        return currentUser.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
