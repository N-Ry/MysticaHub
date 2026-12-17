package com.github.n_ry.backend.project.model;

import com.github.n_ry.backend.user.model.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** ロードマップ上の 1 項目 */
@Entity
@Getter
@Setter
@Table(name = "roadmap_nodes", indexes = @Index(name = "idx_roadmap_nodes_project", columnList = "project_id"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RoadmapNode {
    public enum Type {
        /** 担当者が進める作業 */
        TASK,
        /** 節目。前の項目がすべて終わると達成になるため、状態は保存しない */
        MILESTONE,
        /** 会議や公開日などの予定 */
        EVENT,
        /** 前の項目の成果物を加工し、ファイルを出力する。実行を始めると IN_PROGRESS、出力すると DONE になる */
        SCRIPT
    }

    public enum Status {
        TODO,
        IN_PROGRESS,
        /** 成果物を提出し、承認を待っている。タスクだけで使う */
        IN_REVIEW,
        DONE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Project project;

    /** Type の名前。Project.status と同じ理由で、文字列で持つ */
    @Column(nullable = false)
    private String type;

    /** Status の名前 */
    @Column(nullable = false)
    private String status = Status.TODO.name();

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "text")
    private String description;

    /** イベントでは開催日 */
    private LocalDate dueDate;

    /** 成果物のファイルすべてに付いている必要があるタグ。この列より前に作られた項目では null */
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]")
    private List<String> requiredTags;

    /** 成果物のファイルに使える拡張子。空なら制限しない。この列より前に作られた項目では null */
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]")
    private List<String> allowedExtensions;

    /** RoadmapScript の名前。スクリプトだけで使う */
    private String script;

    /** 最後にスクリプトを実行した人 */
    @ManyToOne(fetch = FetchType.LAZY)
    private User ranBy;

    private Instant ranAt;

    /** 最後の実行に失敗したか。実行したことがなければ null */
    private Boolean runFailed;

    /** 最後の実行で使ったファイルの ID。その後に入力が変わったことを見分ける */
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "bigint[]")
    private List<Long> runInputIds;

    private double x;
    private double y;

    private Instant completedAt;

    /** 承認を待っているか、承認された提出。取り下げや差し戻しで null に戻す */
    @ManyToOne(fetch = FetchType.LAZY)
    private User submittedBy;

    private Instant submittedAt;

    /** 最後に承認または差し戻した人 */
    @ManyToOne(fetch = FetchType.LAZY)
    private User reviewedBy;

    private Instant reviewedAt;

    /** 差し戻しの理由。直したかを確認できるよう、次に承認するまで残す */
    @Column(columnDefinition = "text")
    private String reviewComment;

    /**
     * 内容を編集するたびに増やし、編集中にほかの人が変更したことを見分ける。
     * 移動や着手では編集中の人を妨げないよう、すべての変更で増える @Version は使わない。
     */
    @Column(nullable = false)
    private long version;

    public RoadmapNode(Project project, Type type) {
        this.project = project;
        this.type = type.name();
    }

    public Type type() {
        return Type.valueOf(type);
    }

    public Status status() {
        return Status.valueOf(status);
    }

    public List<String> getRequiredTags() {
        return requiredTags == null ? List.of() : requiredTags;
    }

    public boolean isDone() {
        return status() == Status.DONE;
    }

    public void changeStatus(Status status) {
        this.status = status.name();
        this.completedAt = status == Status.DONE ? Instant.now() : null;
    }

    public void submit(User user) {
        changeStatus(Status.IN_REVIEW);
        this.submittedBy = user;
        // 画面から送り返された値と比べるため、DB に保存すると落ちる桁を先に切り捨てる
        this.submittedAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }

    public void withdraw() {
        changeStatus(Status.IN_PROGRESS);
        this.submittedBy = null;
        this.submittedAt = null;
    }

    public void approve(User reviewer) {
        changeStatus(Status.DONE);
        recordReview(reviewer, Instant.now(), null);
    }

    public void sendBack(User reviewer, String comment) {
        withdraw();
        recordReview(reviewer, Instant.now(), comment);
    }

    public void reopen() {
        withdraw();
        recordReview(null, null, null);
    }

    public void startRun(User user, List<Long> inputIds) {
        changeStatus(Status.IN_PROGRESS);
        this.ranBy = user;
        // 終了時に同じ実行かを比べるため、DB に保存すると落ちる桁を先に切り捨てる
        this.ranAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        this.runFailed = false;
        this.runInputIds = inputIds;
    }

    public void failRun() {
        changeStatus(Status.TODO);
        this.runFailed = true;
    }

    private void recordReview(User reviewer, Instant at, String comment) {
        this.reviewedBy = reviewer;
        this.reviewedAt = at;
        this.reviewComment = comment;
    }
}
