package com.github.n_ry.backend.project.service;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.project.model.Project;
import com.github.n_ry.backend.project.model.ProjectMember;
import org.springframework.stereotype.Component;

import java.util.List;

/** プロジェクトの権限の判定。閲覧と作成は、ログインしていれば誰でもできる */
@Component
public class ProjectAccessPolicy {
    private final RoleChecker roles;

    public ProjectAccessPolicy(RoleChecker roles) {
        this.roles = roles;
    }

    /** 管理者の任命、立ち上げユーザーの交代、削除 */
    public boolean canAdminister(Project project, SecurityUser user) {
        return project.isOwner(user.getUser()) || roles.hasRole(user, "ADMIN");
    }

    /** 内容の変更と、メンバーの追加・削除 */
    public boolean canEdit(Project project, List<ProjectMember> members, SecurityUser user) {
        return canAdminister(project, user)
                || members.stream().anyMatch(member -> member.isManager() && isSelf(member, user));
    }

    public boolean isJoined(Project project, List<ProjectMember> members, SecurityUser user) {
        return project.isOwner(user.getUser()) || members.stream().anyMatch(member -> isSelf(member, user));
    }

    private static boolean isSelf(ProjectMember member, SecurityUser user) {
        return member.getUser().getId().equals(user.getUser().getId());
    }
}
