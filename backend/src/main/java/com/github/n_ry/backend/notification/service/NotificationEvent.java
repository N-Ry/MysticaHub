package com.github.n_ry.backend.notification.service;

import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.notification.model.NotificationType;
import com.github.n_ry.backend.user.model.User;

/**
 * 通知を送る。役割あての種類では recipientId を null にする。
 *
 * @param projectId 対象がプロジェクトかそのタスクでなければ null
 * @param actorId 操作した人。自分の操作は知らせないため、宛先から除く
 */
public record NotificationEvent(
        NotificationType type, Long recipientId, Long targetId, Long projectId,
        String title, Long actorId, String actorName, String detail
) {
    /** @param actor 裏で進んだ処理の結果など、本人の操作でも知らせる場合は null */
    public static NotificationEvent toUser(
            NotificationType type, User recipient, Long targetId, String title, User actor, String detail
    ) {
        return create(type, recipient.getId(), targetId, null, title, actor, detail);
    }

    /** プロジェクトについて、1 人に送る */
    public static NotificationEvent toProjectUser(
            NotificationType type, User recipient, Long projectId, String title, User actor
    ) {
        return create(type, recipient.getId(), projectId, projectId, title, actor, null);
    }

    /** プロジェクトのタスクについて、1 人に送る */
    public static NotificationEvent toTaskUser(
            NotificationType type, Long recipientId, Long projectId, Long nodeId, String title, User actor, String detail
    ) {
        return create(type, recipientId, nodeId, projectId, title, actor, detail);
    }

    /** 種類ごとに決まっている役割の全員に送る */
    public static NotificationEvent toRole(NotificationType type, Long targetId, String title, User actor) {
        return create(type, null, targetId, null, title, actor, null);
    }

    /** サーバーの異常を知らせる。自分で始めた処理でも、画面を離れていると気づけないため、実行した人にも届く */
    public static NotificationEvent ofServer(NotificationType type, WorldErrorCode error) {
        return create(type, null, 0L, null, "", null, error == null ? null : error.name());
    }

    private static NotificationEvent create(
            NotificationType type, Long recipientId, Long targetId, Long projectId,
            String title, User actor, String detail
    ) {
        return new NotificationEvent(type, recipientId, targetId, projectId, title,
                actor == null ? null : actor.getId(), actor == null ? null : actor.getDisplayName(), detail);
    }
}
