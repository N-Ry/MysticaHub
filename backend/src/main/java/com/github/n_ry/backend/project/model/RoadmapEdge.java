package com.github.n_ry.backend.project.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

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

    /** target のどの入力に使うか。入力が無い項目では null */
    @Setter
    @ManyToOne(fetch = FetchType.LAZY)
    private RoadmapScriptInput input;

    public RoadmapEdge(RoadmapNode source, RoadmapNode target, RoadmapScriptInput input) {
        this.source = source;
        this.target = target;
        this.input = input;
    }
}
