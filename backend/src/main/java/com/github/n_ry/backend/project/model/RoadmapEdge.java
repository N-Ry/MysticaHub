package com.github.n_ry.backend.project.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** source が終わったら target に進める、という順番。循環しないことは RoadmapGraph で確かめる */
@Entity
@Getter
@Table(
        name = "roadmap_edges",
        uniqueConstraints = @UniqueConstraint(name = "uk_roadmap_edges", columnNames = {"source_id", "target_id"})
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RoadmapEdge {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private RoadmapNode source;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private RoadmapNode target;

    public RoadmapEdge(RoadmapNode source, RoadmapNode target) {
        this.source = source;
        this.target = target;
    }
}
