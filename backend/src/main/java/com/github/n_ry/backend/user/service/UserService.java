package com.github.n_ry.backend.user.service;

import com.github.n_ry.backend.auth.dto.UserResponse;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.user.repository.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserService {
    private final UserRepository userRepository;
    private final ApplicationEventPublisher events;

    public UserService(UserRepository userRepository, ApplicationEventPublisher events) {
        this.userRepository = userRepository;
        this.events = events;
    }

    public Page<UserResponse> findUsers(Pageable pageable) {
        return userRepository.findAll(pageable)
                .map(UserResponse::from);
    }

    @Transactional
    public UserResponse enable(Long id) {
        userRepository.enable(id);
        return UserResponse.from(find(id));
    }

    @Transactional
    public UserResponse lock(Long id, User operator) {
        // 管理者が一人もいなくなるのを防ぐ
        if (id.equals(operator.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "自分のアカウントはロックできません");
        }

        userRepository.updateLocked(id, true);
        User user = find(id);
        events.publishEvent(new UserLockedEvent(user.getEmail()));
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse unlock(Long id) {
        userRepository.updateLocked(id, false);
        return UserResponse.from(find(id));
    }

    private User find(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
