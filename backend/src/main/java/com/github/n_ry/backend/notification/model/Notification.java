package com.github.n_ry.backend.notification.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** 1 人に届いた 1 件の通知。対象が削除されても読めるよう、件名などは写しを持つ */
@Entity
@Getter
@Table(name = "notifications", indexes = @Index(name = "idx_notifications_recipient", columnList = "recipient_id, id"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "recipient_id", nullable = false)
    private Long recipientId;

    /** NotificationType の名前。値を足しても DB の制約に掛からないよう、文字列で持つ */
    @Column(nullable = false)
    private String type;

    /** 対象が決まっていない、サーバーの通知では 0 */
    @Column(nullable = false)
    private Long targetId;

    /** 対象がプロジェクトかそのタスクのときだけ入る。画面で対象を開くのに使う */
    private Long projectId;

    @Column(nullable = false)
    private String title;

    private String actorName;

    /** 承認者のコメント、または失敗した理由（WorldErrorCode の名前） */
    @Column(columnDefinition = "text")
    private String detail;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    private Instant readAt;

    public Notification(
            Long recipientId, NotificationType type, Long targetId, Long projectId,
            String title, String actorName, String detail
    ) {
        this.recipientId = recipientId;
        this.type = type.name();
        this.targetId = targetId;
        this.projectId = projectId;
        this.title = title;
        this.actorName = actorName;
        this.detail = detail;
    }
}
