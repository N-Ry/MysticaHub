package com.github.n_ry.backend.project.model;

import com.github.n_ry.backend.user.model.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** タスクの担当者。プロジェクトの参加者だけがなれる */
@Entity
@Getter
@Table(
        name = "roadmap_assignees",
        uniqueConstraints = @UniqueConstraint(name = "uk_roadmap_assignees", columnNames = {"node_id", "user_id"})
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RoadmapAssignee {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private RoadmapNode node;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User user;

    public RoadmapAssignee(RoadmapNode node, User user) {
        this.node = node;
        this.user = user;
    }
}
