package com.github.n_ry.backend.project.dto;

import com.github.n_ry.backend.project.model.Project;
import com.github.n_ry.backend.project.model.ProjectMember;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * プロジェクトのレスポンス（一覧・詳細共通）。
 *
 * @param owner         この項目ができる前のプロジェクトでは null
 * @param members       立ち上げユーザーを含まない
 * @param progress      タスクの進み具合
 * @param joined        リクエストしたユーザーが参加しているか（立ち上げユーザーを含む）
 * @param canEdit       内容と参加者を変更できるか
 * @param canAdminister 管理者の任命、立ち上げユーザーの交代、削除ができるか
 */
public record ProjectResponse(
        Long id,
        String name,
        String description,
        String status,
        LocalDate startDate,
        LocalDate dueDate,
        Instant createdAt,
        long version,
        ProjectPerson owner,
        List<Member> members,
        Progress progress,
        boolean joined,
        boolean canEdit,
        boolean canAdminister
) {
    public record Progress(long total, long done) {}

    public record Member(ProjectPerson user, String role, Instant joinedAt) {}

    public static ProjectResponse from(
            Project project, List<ProjectMember> members, ProjectProgress progress,
            boolean joined, boolean canEdit, boolean canAdminister
    ) {
        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getDescription(),
                project.getStatus(),
                project.getStartDate(),
                project.getDueDate(),
                project.getCreatedAt(),
                project.getVersion(),
                project.getOwner() == null ? null : ProjectPerson.from(project.getOwner()),
                members.stream()
                        .map(member -> new Member(
                                ProjectPerson.from(member.getUser()), member.getRole(), member.getJoinedAt()))
                        .toList(),
                new Progress(progress.total(), progress.done()),
                joined,
                canEdit,
                canAdminister
        );
    }
}
