package com.github.n_ry.backend.auth.service;

import com.github.n_ry.backend.notification.model.NotificationType;
import com.github.n_ry.backend.notification.service.NotificationEvent;
import com.github.n_ry.backend.user.model.Role;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.user.model.Username;
import com.github.n_ry.backend.user.repository.RoleRepository;
import com.github.n_ry.backend.user.repository.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
public class AuthService {
    /** フロントエンドの utils/username.js と揃える */
    private static final int MAX_DISPLAY_NAME_LENGTH = 30;

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;

    public AuthService(
            AuthenticationManager authenticationManager,
            UserRepository userRepository, RoleRepository roleRepository,
            PasswordEncoder passwordEncoder,
            ApplicationEventPublisher events
    ) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.events = events;
    }

    public Authentication authenticate(
            String email,
            String password
    ) {
        return authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(
                        email,
                        password
                )
        );
    }

    public User findUser(Authentication authentication) {
        return userRepository
                .findByEmail(authentication.getName())
                .orElseThrow();
    }

    /** 最終ログイン日時を記録し、記録後のユーザーを返す */
    @Transactional
    public User recordLogin(Authentication authentication) {
        userRepository.updateLastLoginAt(authentication.getName(), LocalDateTime.now(ZoneOffset.UTC));
        return findUser(authentication);
    }

    /** ユーザーネームをまだ持たない既存ユーザーのために作成する。作成した後は変更できない */
    @Transactional
    public User createUsername(Authentication authentication, String value) {
        String email = authentication.getName();
        String username = requireAvailableUsername(value);

        try {
            if (userRepository.createUsername(email, username) == 0) {
                throw new AccountException(AccountException.Code.USERNAME_ALREADY_SET);
            }
        } catch (DataIntegrityViolationException e) {
            // 確認した直後に、別の人が同じものを登録した場合
            throw new AccountException(AccountException.Code.USERNAME_UNAVAILABLE);
        }
        return findUser(authentication);
    }

    /** 自分の表示名を変更し、変更後のユーザーを返す。ほかの人と同じ名前でもよい */
    @Transactional
    public User updateDisplayName(Authentication authentication, String value) {
        userRepository.updateDisplayName(authentication.getName(), requireDisplayName(value));
        return findUser(authentication);
    }

    private static String requireDisplayName(String value) {
        String displayName = value == null ? "" : value.strip();
        if (displayName.isEmpty() || displayName.length() > MAX_DISPLAY_NAME_LENGTH) {
            throw new AccountException(AccountException.Code.INVALID_DISPLAY_NAME);
        }
        return displayName;
    }

    private String requireAvailableUsername(String value) {
        String username = Username.normalize(value);
        if (!Username.isValid(username)) throw new AccountException(AccountException.Code.INVALID_USERNAME);

        if (Username.isReserved(username) || userRepository.findByUsername(username).isPresent()) {
            throw new AccountException(AccountException.Code.USERNAME_UNAVAILABLE);
        }
        return username;
    }

    public User register(String email, String password, String displayNameValue, String usernameValue) {
        if (userRepository.findByEmail(email).isPresent()) {
            throw new AccountException(AccountException.Code.EMAIL_ALREADY_REGISTERED);
        }
        String displayName = requireDisplayName(displayNameValue);
        String username = requireAvailableUsername(usernameValue);

        String encodedPassword = passwordEncoder.encode(password);

        List<Role> roles = List.of(roleRepository.findByName("GUEST").orElseThrow());

        User user = new User(
                email,
                encodedPassword,
                displayName,
                roles
        );
        user.setUsername(username);

        User saved = userRepository.save(user);
        events.publishEvent(NotificationEvent.toRole(
                NotificationType.USER_REGISTERED, saved.getId(), saved.getDisplayName(), saved));
        return saved;
    }
}
