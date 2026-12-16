package com.github.n_ry.backend.project.model;

import com.github.n_ry.backend.user.model.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** 立ち上げユーザー以外の参加者 */
@Entity
@Getter
@Table(
        name = "project_members",
        uniqueConstraints = @UniqueConstraint(name = "uk_project_members", columnNames = {"project_id", "user_id"})
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProjectMember {
    public enum Role { MANAGER, MEMBER }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User user;

    /** Role の名前。Project.status と同じ理由で、文字列で持つ */
    @Column(nullable = false)
    private String role;

    @Column(nullable = false)
    private Instant joinedAt = Instant.now();

    public ProjectMember(Project project, User user, Role role) {
        this.project = project;
        this.user = user;
        this.role = role.name();
    }

    public boolean isManager() {
        return Role.MANAGER.name().equals(role);
    }

    public void setRole(Role role) {
        this.role = role.name();
    }
}
