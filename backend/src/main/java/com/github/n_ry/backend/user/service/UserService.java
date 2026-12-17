package com.github.n_ry.backend.user.service;

import com.github.n_ry.backend.notification.model.NotificationType;
import com.github.n_ry.backend.notification.model.NotificationType.Target;
import com.github.n_ry.backend.notification.service.NotificationEvent;
import com.github.n_ry.backend.notification.service.TargetHandledEvent;
import com.github.n_ry.backend.user.dto.AdminUserResponse;
import com.github.n_ry.backend.user.dto.RoleResponse;
import com.github.n_ry.backend.user.model.Role;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.user.model.Username;
import com.github.n_ry.backend.user.repository.RoleRepository;
import com.github.n_ry.backend.user.repository.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class UserService {
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final ApplicationEventPublisher events;

    public UserService(UserRepository userRepository, RoleRepository roleRepository, ApplicationEventPublisher events) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.events = events;
    }

    /** 空文字の条件では絞り込まない */
    public Page<AdminUserResponse> findUsers(String keyword, String status, String role, Pageable pageable) {
        String normalized = keyword.strip().toLowerCase(Locale.ROOT);
        // アドレス全体でも探せるようにする。@ 以降は全員同じで、DB には保存していない
        if (normalized.endsWith(Username.DOMAIN)) {
            normalized = normalized.substring(0, normalized.length() - Username.DOMAIN.length());
        }

        return userRepository.search(normalized, status, role, pageable)
                .map(AdminUserResponse::from);
    }

    public List<RoleResponse> findRoles() {
        return roleRepository.findAll(Sort.by("id")).stream()
                .map(RoleResponse::from)
                .toList();
    }

    @Transactional
    public AdminUserResponse changeRole(Long id, String roleName, User operator) {
        // 管理者が一人もいなくなるのを防ぐ
        if (id.equals(operator.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "自分のロールは変更できません");
        }

        Role role = roleRepository.findByName(roleName)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "存在しないロールです"));
        User user = find(id);
        boolean changed = user.getRoles().stream().noneMatch(current -> current.getName().equals(roleName));
        user.setRoles(new ArrayList<>(List.of(role)));
        if (changed) {
            events.publishEvent(NotificationEvent.toUser(
                    NotificationType.ROLE_CHANGED, user, id, role.getName(), operator, null));
        }
        return AdminUserResponse.from(user);
    }

    @Transactional
    public AdminUserResponse enable(Long id) {
        userRepository.enable(id);
        events.publishEvent(new TargetHandledEvent(Target.USER, id));
        return AdminUserResponse.from(find(id));
    }

    /** 承認待ちのユーザーを却下する。アカウントは残るため、あとから取り消せる */
    @Transactional
    public AdminUserResponse reject(Long id) {
        int updated = userRepository.reject(id);
        User user = find(id);
        if (updated == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "承認待ちのユーザーではありません");
        }

        events.publishEvent(new TargetHandledEvent(Target.USER, id));
        return AdminUserResponse.from(user);
    }

    /** 却下を取り消し、承認待ちに戻す */
    @Transactional
    public AdminUserResponse restore(Long id) {
        userRepository.restore(id);
        return AdminUserResponse.from(find(id));
    }

    @Transactional
    public AdminUserResponse lock(Long id, User operator) {
        // 管理者が一人もいなくなるのを防ぐ
        if (id.equals(operator.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "自分のアカウントはロックできません");
        }

        userRepository.updateLocked(id, true);
        User user = find(id);
        events.publishEvent(new UserLockedEvent(user.getEmail()));
        // 有効化せずにロックした場合も、有効化待ちではなくなる
        events.publishEvent(new TargetHandledEvent(Target.USER, id));
        return AdminUserResponse.from(user);
    }

    @Transactional
    public AdminUserResponse unlock(Long id) {
        userRepository.updateLocked(id, false);
        return AdminUserResponse.from(find(id));
    }

    private User find(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
