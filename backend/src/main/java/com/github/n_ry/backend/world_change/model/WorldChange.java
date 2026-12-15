package com.github.n_ry.backend.world_change.model;

import com.github.n_ry.backend.user.model.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** 手元で作業した範囲を、サーバーのワールドへ取り込む申請 */
@Entity
@Getter
@Setter
@Table(name = "world_changes")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorldChange {
    public enum Status {
        /** 範囲を予約して作業中。差し戻された場合もここに戻る */
        RESERVED,
        /** アップロードした内容を確認中 */
        CHECKING,
        /** 承認待ち */
        SUBMITTED,
        APPROVED,
        MERGED,
        REVERTED
    }

    public enum Dimension {
        OVERWORLD, THE_NETHER, THE_END;

        /** ワールドのフォルダからの相対パス */
        public String folder() {
            return "dimensions/minecraft/" + name().toLowerCase();
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Dimension dimension;

    @Embedded
    private ChunkArea area;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.RESERVED;

    @ManyToOne(optional = false)
    private User author;

    @ManyToOne
    private User reviewer;

    @Column(columnDefinition = "text")
    private String comment;

    @Column(columnDefinition = "text")
    private String reviewComment;

    private int changedChunks;
    private int changedBlocks;
    private int commandBlocks;

    /** 範囲外で変更されていて、取り込まれないチャンクの数 */
    private int outsideChunks;

    /** 手元に持ち帰った後、サーバー側でも変わったチャンク（"x z:内容の指紋" のカンマ区切り） */
    @Column(nullable = false, columnDefinition = "text")
    private String conflicts = "";

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    /** 手元用のワールドを書き出した日時 */
    private Instant snapshotAt;
    private Instant submittedAt;
    private Instant reviewedAt;
    private Instant mergedAt;

    /** 反映した後にワールド全体が上書きされた日時。元の地形が無いため、取り消せなくなる */
    private Instant overriddenAt;

    public WorldChange(String title, Dimension dimension, ChunkArea area, User author) {
        this.title = title;
        this.dimension = dimension;
        this.area = area;
        this.author = author;
    }

    public boolean isAuthor(User user) {
        return author.getId().equals(user.getId());
    }

    public boolean overlaps(WorldChange other) {
        return dimension == other.dimension && area.overlaps(other.area);
    }
}
