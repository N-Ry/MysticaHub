package com.github.n_ry.backend.notification.dto;

import com.github.n_ry.backend.notification.model.Notification;

import java.time.Instant;

public record NotificationResponse(
        Long id, String type, Long targetId, Long projectId,
        String title, String actor, String detail, Instant createdAt, boolean read
) {
    public static NotificationResponse from(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getTargetId(),
                notification.getProjectId(),
                notification.getTitle(),
                notification.getActorName(),
                notification.getDetail(),
                notification.getCreatedAt(),
                notification.getReadAt() != null
        );
    }
}
