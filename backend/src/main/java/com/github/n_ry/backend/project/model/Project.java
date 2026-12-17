package com.github.n_ry.backend.project.model;

import com.github.n_ry.backend.user.model.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;
import java.time.LocalDate;

/** 後から足した列は、既存の行があっても追加できるよう、null を許すか DB 側の初期値を付けている */
@Entity
@Getter
@Setter
@Table(name = "projects")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Project {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(columnDefinition = "text")
    private String description;

    /** 立ち上げユーザー。project_members には含めない。この列ができる前のプロジェクトでは null */
    @ManyToOne(fetch = FetchType.LAZY)
    private User owner;

    /** ProjectStatus の名前。値を足しても DB の制約に掛からないよう、文字列で持つ */
    @Column(nullable = false)
    @ColumnDefault("'PLANNING'")
    private String status = ProjectStatus.PLANNING.name();

    private LocalDate startDate;
    private LocalDate dueDate;

    private Instant createdAt;

    /** 完了すると、プロジェクトも完了になる項目。決めていなければ null */
    private Long completionNodeId;

    /** 最後に確かめたとき、その項目が完了していたか。状態を手動で変えた後に、同じ完了で上書きしないために使う */
    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean completionReached;

    /** 編集中にほかの人が変更したことを見分ける */
    @Version
    @Column(nullable = false)
    @ColumnDefault("0")
    private long version;

    public Project(String name, User owner) {
        this.name = name;
        this.owner = owner;
        this.createdAt = Instant.now();
    }

    public void clearCompletionNode() {
        completionNodeId = null;
        completionReached = false;
    }

    /** 完了と未完了が切り替わったときだけ状態を変え、手動で設定した状態を残す。中止したプロジェクトは変えない */
    public void updateCompletion(boolean reached) {
        if (reached && !completionReached && ProjectStatus.valueOf(status) != ProjectStatus.CANCELLED) {
            status = ProjectStatus.COMPLETED.name();
        } else if (!reached && completionReached && ProjectStatus.valueOf(status) == ProjectStatus.COMPLETED) {
            status = ProjectStatus.ACTIVE.name();
        }
        completionReached = reached;
    }

    public boolean isOwner(User user) {
        return isOwner(user.getId());
    }

    public boolean isOwner(Long userId) {
        return owner != null && owner.getId().equals(userId);
    }
}
