package com.github.n_ry.backend.notification.repository;

import com.github.n_ry.backend.notification.model.Notification;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findByRecipientIdAndTypeInOrderByIdDesc(Long recipientId, Collection<String> types, Limit limit);

    long countByRecipientIdAndTypeInAndReadAtIsNull(Long recipientId, Collection<String> types);

    @Modifying
    @Query("update Notification n set n.readAt = :at where n.id = :id and n.recipientId = :recipientId and n.readAt is null")
    int markRead(Long id, Long recipientId, Instant at);

    @Modifying
    @Query("update Notification n set n.readAt = :at where n.recipientId = :recipientId and n.id <= :lastId and n.readAt is null")
    int markReadUpTo(Long lastId, Long recipientId, Instant at);

    /** 宛先によらず、対象に関する通知をすべて既読にする */
    @Modifying
    @Query("update Notification n set n.readAt = :at where n.targetId = :targetId and n.type in :types and n.readAt is null")
    int markTargetRead(Long targetId, Collection<String> types, Instant at);

    @Modifying
    @Query("delete from Notification n where n.createdAt < :before")
    int deleteOlderThan(Instant before);
}
