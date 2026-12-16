package com.github.n_ry.backend.notification.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.notification.dto.NotificationResponse;
import com.github.n_ry.backend.notification.service.NotificationService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** ログインしていれば誰でも使える。扱えるのは自分あての通知だけ */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    public List<NotificationResponse> getNotifications(@AuthenticationPrincipal SecurityUser user) {
        return service.findRecent(user);
    }

    @GetMapping("/unread-count")
    public Map<String, Long> getUnreadCount(@AuthenticationPrincipal SecurityUser user) {
        return Map.of("count", service.countUnread(user));
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@PathVariable long id, @AuthenticationPrincipal SecurityUser user) {
        service.markRead(id, user);
    }

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead(@RequestParam long lastId, @AuthenticationPrincipal SecurityUser user) {
        service.markReadUpTo(lastId, user);
    }
}
