package com.github.n_ry.backend.notification.service;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.notification.dto.NotificationResponse;
import com.github.n_ry.backend.notification.model.Notification;
import com.github.n_ry.backend.notification.model.NotificationType;
import com.github.n_ry.backend.notification.repository.NotificationRepository;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.user.repository.UserRepository;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

@Service
public class NotificationService {
    private static final Limit LIST_LIMIT = Limit.of(50);
    private static final Duration KEEP = Duration.ofDays(90);

    private final NotificationRepository repository;
    private final UserRepository users;
    private final RoleChecker roles;

    public NotificationService(NotificationRepository repository, UserRepository users, RoleChecker roles) {
        this.repository = repository;
        this.users = users;
        this.roles = roles;
    }

    // ===== 受け取る人 =====

    /** 新しい順 */
    public List<NotificationResponse> findRecent(SecurityUser user) {
        return repository.findByRecipientIdAndTypeInOrderByIdDesc(user.getUser().getId(), visibleTypes(user), LIST_LIMIT)
                .stream()
                .map(NotificationResponse::from)
                .toList();
    }

    public long countUnread(SecurityUser user) {
        return repository.countByRecipientIdAndTypeInAndReadAtIsNull(user.getUser().getId(), visibleTypes(user));
    }

    @Transactional
    public void markRead(long id, SecurityUser user) {
        repository.markRead(id, user.getUser().getId(), Instant.now());
    }

    /** 画面を開いた後に届いたものまで既読にしないよう、見えていた最後の通知までに限る */
    @Transactional
    public void markReadUpTo(long lastId, SecurityUser user) {
        repository.markReadUpTo(lastId, user.getUser().getId(), Instant.now());
    }

    /** 役割が下がった後に、以前の役割あての通知を見せない */
    private List<String> visibleTypes(SecurityUser user) {
        return Arrays.stream(NotificationType.values())
                .filter(type -> type.role() == null || roles.hasRole(user, type.role()))
                .map(Enum::name)
                .toList();
    }

    // ===== 送る側。コミット直後にも呼ばれ、そこでは元のトランザクションに書き込めないため、新しく始める =====

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void send(NotificationEvent event) {
        List<Long> recipients = event.recipientId() != null
                ? List.of(event.recipientId())
                : users.findByEnabledTrueAndLockedFalse().stream()
                        .filter(user -> roles.hasRole(new SecurityUser(user), event.type().role()))
                        .map(User::getId)
                        .toList();

        repository.saveAll(recipients.stream()
                .filter(id -> !id.equals(event.actorId()))
                .map(id -> new Notification(
                        id, event.type(), event.targetId(), event.projectId(),
                        event.title(), event.actorName(), event.detail()))
                .toList());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markHandled(TargetHandledEvent event) {
        List<String> types = Arrays.stream(NotificationType.values())
                .filter(type -> type.requestsAction() && type.target() == event.target())
                .map(Enum::name)
                .toList();
        repository.markTargetRead(event.targetId(), types, Instant.now());
    }

    @Scheduled(cron = "0 30 4 * * *", zone = "Asia/Tokyo")
    @Transactional
    public void deleteOld() {
        repository.deleteOlderThan(Instant.now().minus(KEEP));
    }
}
