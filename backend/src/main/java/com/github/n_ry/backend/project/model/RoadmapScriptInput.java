package com.github.n_ry.backend.project.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.List;

/** スクリプトの実行や、マイルストーンの達成に必要なファイルの種類と数。前の項目は、この入力ごとにつなぐ */
@Entity
@Getter
@Table(name = "roadmap_script_inputs", indexes = @Index(name = "idx_roadmap_script_inputs_node", columnList = "node_id"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RoadmapScriptInput {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private RoadmapNode node;

    @Column(nullable = false)
    private String name;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]", nullable = false)
    private List<String> tags;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]", nullable = false)
    private List<String> extensions;

    /** 必要なファイルの数。可変なら null で、1 つ以上あればよい */
    private Integer fileCount;

    public RoadmapScriptInput(RoadmapNode node) {
        this.node = node;
    }

    public void update(String name, RoadmapFileType fileType, Integer fileCount) {
        this.name = name;
        this.tags = fileType.tags();
        this.extensions = fileType.extensions();
        this.fileCount = fileCount;
    }

    /** @param output つなぐ項目が出すファイルの条件。ファイルを出さない項目では null */
    public boolean accepts(RoadmapFileType output) {
        return output != null && new RoadmapFileType(tags, extensions).covers(output);
    }

    /** 1 つの項目は 1 つ以上のファイルを出すため、固定の数より多くの項目はつなげない */
    public boolean hasRoomFor(long sources) {
        return fileCount == null || sources <= fileCount;
    }

    public boolean isFilledBy(int files) {
        return fileCount == null ? files > 0 : files == fileCount;
    }
}
