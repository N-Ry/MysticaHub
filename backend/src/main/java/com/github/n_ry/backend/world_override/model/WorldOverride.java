package com.github.n_ry.backend.world_override.model;

import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.user.model.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** ワールド全体を、手元のワールドで上書きする提案 */
@Entity
@Table(name = "world_overrides")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorldOverride {
    public enum Status {
        /** ZIP を受け取っている途中。検査に落ちた場合もここに戻り、errorCode が入る */
        UPLOADING,
        CHECKING,
        /** 承認待ち */
        SUBMITTED,
        /** 承認済みで、上書きの実行待ち */
        APPROVED,
        REJECTED,
        APPLIED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "text")
    private String comment;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.UPLOADING;

    @ManyToOne(optional = false)
    private User author;

    /** 提案者と同じ場合は自己承認 */
    @ManyToOne
    private User reviewer;

    /** 上書きを実行した人 */
    @ManyToOne
    private User appliedBy;

    @Column(columnDefinition = "text")
    private String reviewComment;

    /** 検査に落ちた理由（WorldErrorCode の名前）。値を足しても DB の制約に掛からないよう、文字列で持つ */
    private String errorCode;

    /** どこに問題があったかの補足 */
    @Column(columnDefinition = "text")
    private String errorDetail;

    /** ZIP の大きさ（バイト） */
    private long size;

    private int regionFiles;

    /** 含まれるデータパックの名前（改行区切り）。上書きでは取り込まないことを知らせる */
    @Column(nullable = false, columnDefinition = "text")
    private String datapacks = "";

    /** 提案されたワールドを保存した版。検査が済むまでは null */
    private String versionName;
    private Integer dataVersion;

    /** 提案されたワールドが最後に保存された日時 */
    private Instant lastPlayedAt;

    /** 上書きの直前に取ったバックアップの名前 */
    private String backupName;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();
    private Instant submittedAt;
    private Instant reviewedAt;
    private Instant appliedAt;

    public WorldOverride(String title, String comment, long size, User author) {
        this.title = title;
        this.comment = comment;
        this.size = size;
        this.author = author;
    }

    public void setError(WorldErrorCode code, String detail) {
        this.errorCode = code.name();
        this.errorDetail = detail;
    }

    public void clearError() {
        this.errorCode = null;
        this.errorDetail = null;
    }

    public boolean isAuthor(User user) {
        return author.getId().equals(user.getId());
    }
}
