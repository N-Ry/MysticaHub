package com.github.n_ry.backend.project.model;

import com.github.n_ry.backend.storage.model.FileMetadata;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * タスクの成果物。アップロード済みのファイルを指す。
 * ファイルを削除しても何を提出したか分かるよう、外部キーにはせず、ID と名前の写しを持つ。
 */
@Entity
@Getter
@Table(
        name = "roadmap_deliverables",
        uniqueConstraints = @UniqueConstraint(name = "uk_roadmap_deliverables", columnNames = {"node_id", "file_id"})
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RoadmapDeliverable {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private RoadmapNode node;

    @Column(nullable = false)
    private Long fileId;

    /** 公開されていたときの名前。ファイルの削除後は全員に見えるため、一度も公開されていなければ null のままにする */
    private String name;

    public RoadmapDeliverable(RoadmapNode node, FileMetadata file) {
        this.node = node;
        this.fileId = file.getId();
        rememberName(file);
    }

    public void rememberName(FileMetadata file) {
        if (Boolean.TRUE.equals(file.getIsPublic())) {
            this.name = file.getName();
        }
    }
}
