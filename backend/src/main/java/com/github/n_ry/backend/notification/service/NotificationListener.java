package com.github.n_ry.backend.notification.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 各機能の出来事を通知にする。通知に失敗しても、元の処理は失敗させない。
 * ワールドの処理はトランザクションの外で動くため、fallbackExecution が無いと何も届かない。
 */
@Component
public class NotificationListener {
    private static final Logger LOGGER = LoggerFactory.getLogger(NotificationListener.class);

    private final NotificationService service;

    public NotificationListener(NotificationService service) {
        this.service = service;
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onNotification(NotificationEvent event) {
        try {
            service.send(event);
        } catch (RuntimeException e) {
            LOGGER.error("通知を保存できませんでした: {} {}", event.type(), event.targetId(), e);
        }
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onTargetHandled(TargetHandledEvent event) {
        try {
            service.markHandled(event);
        } catch (RuntimeException e) {
            LOGGER.error("対応済みの通知を既読にできませんでした: {} {}", event.target(), event.targetId(), e);
        }
    }
}
