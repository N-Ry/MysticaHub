package com.github.n_ry.backend.user.controller;

import com.github.n_ry.backend.auth.controller.AuthController;
import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.AuthService;
import com.github.n_ry.backend.auth.service.CustomUserDetailsService;
import com.github.n_ry.backend.config.SecurityConfig;
import com.github.n_ry.backend.notification.model.NotificationType;
import com.github.n_ry.backend.notification.service.NotificationEvent;
import com.github.n_ry.backend.notification.service.TargetHandledEvent;
import com.github.n_ry.backend.user.model.Role;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.user.repository.RoleRepository;
import com.github.n_ry.backend.user.repository.UserRepository;
import com.github.n_ry.backend.user.service.UserLockedEvent;
import com.github.n_ry.backend.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({UserController.class, AuthController.class})
@Import({SecurityConfig.class, UserService.class, AuthService.class, CustomUserDetailsService.class})
@RecordApplicationEvents
class UserManagementTest {
    @Autowired
    private MockMvc mvc;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private ApplicationEvents events;
    @MockitoBean
    private UserRepository users;
    @MockitoBean
    private RoleRepository roles;

    private User admin;
    private User guest;

    @BeforeEach
    void setUp() {
        admin = save(1L, "ADMIN");
        guest = save(2L, "GUEST");
        when(users.search(any(), any(), any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(guest, admin)));
    }

    @Test
    void onlyAdminsManageUsers() throws Exception {
        User moderator = save(3L, "MODERATOR");

        for (User denied : List.of(guest, moderator)) {
            mvc.perform(get("/api/user/list").with(as(denied))).andExpect(status().isForbidden());
            for (String action : List.of("enable", "lock", "unlock")) {
                mvc.perform(post("/api/user/2/" + action).with(as(denied))).andExpect(status().isForbidden());
            }
        }
        verify(users, never()).enable(any());
        verify(users, never()).updateLocked(any(), anyBoolean());

        mvc.perform(get("/api/user/list").with(as(admin))).andExpect(status().isOk());
        for (String action : List.of("enable", "lock", "unlock")) {
            mvc.perform(post("/api/user/2/" + action).with(as(admin))).andExpect(status().isOk());
        }
        verify(users).enable(2L);
        verify(users).updateLocked(2L, true);
        verify(users).updateLocked(2L, false);
        assertEquals(List.of(new UserLockedEvent(guest.getEmail())), events.stream(UserLockedEvent.class).toList());
    }

    @Test
    void onlyAdminsRejectAndRestoreUsers() throws Exception {
        User moderator = save(3L, "MODERATOR");
        when(users.reject(2L)).thenReturn(1);

        for (String action : List.of("reject", "restore")) {
            mvc.perform(post("/api/user/2/" + action)).andExpect(status().isForbidden());
            for (User denied : List.of(guest, moderator)) {
                mvc.perform(post("/api/user/2/" + action).with(as(denied))).andExpect(status().isForbidden());
            }
        }
        verify(users, never()).reject(any());
        verify(users, never()).restore(any());

        guest.setRejected(true);
        mvc.perform(post("/api/user/2/reject").with(as(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$.rejected").value(true));
        assertEquals(List.of(new TargetHandledEvent(NotificationType.Target.USER, 2L)),
                events.stream(TargetHandledEvent.class).toList());

        guest.setRejected(false);
        mvc.perform(post("/api/user/2/restore").with(as(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$.rejected").value(false));
        verify(users).restore(2L);
    }

    @Test
    void onlyPendingUsersCanBeRejected() throws Exception {
        // 承認待ちでなければ、1 件も更新されない
        when(users.reject(any())).thenReturn(0);

        mvc.perform(post("/api/user/2/reject").with(as(admin))).andExpect(status().isConflict());
        mvc.perform(post("/api/user/99/reject").with(as(admin))).andExpect(status().isNotFound());
        mvc.perform(post("/api/user/99/restore").with(as(admin))).andExpect(status().isNotFound());
        assertEquals(0, events.stream(TargetHandledEvent.class).count());
    }

    @Test
    void adminsCannotLockThemselves() throws Exception {
        mvc.perform(post("/api/user/1/lock").with(as(admin))).andExpect(status().isConflict());
        verify(users, never()).updateLocked(any(), anyBoolean());
    }

    @Test
    void onlyAdminsChangeRoles() throws Exception {
        User moderator = save(3L, "MODERATOR");
        when(roles.findByName("MODERATOR")).thenReturn(Optional.of(moderator.getRoles().getFirst()));

        for (User denied : List.of(guest, moderator)) {
            mvc.perform(get("/api/user/roles").with(as(denied))).andExpect(status().isForbidden());
            changeRole(denied, 2L, "MODERATOR").andExpect(status().isForbidden());
        }
        assertEquals("GUEST", guest.getRoles().getFirst().getName());

        changeRole(admin, 2L, "MODERATOR").andExpect(status().isOk())
                .andExpect(jsonPath("$.roleName").value("MODERATOR"));
        assertEquals("MODERATOR", guest.getRoles().getFirst().getName());

        // 同じロールを選び直しても、もう一度は知らせない
        changeRole(admin, 2L, "MODERATOR").andExpect(status().isOk());
        assertEquals(List.of(NotificationEvent.toUser(NotificationType.ROLE_CHANGED, guest, 2L, "MODERATOR", admin, null)),
                events.stream(NotificationEvent.class).toList());
    }

    @Test
    void invalidRoleChangeIsRejected() throws Exception {
        when(roles.findByName("GUEST")).thenReturn(Optional.of(guest.getRoles().getFirst()));

        changeRole(admin, 1L, "GUEST").andExpect(status().isConflict());
        changeRole(admin, 2L, "UNKNOWN").andExpect(status().isBadRequest());
        changeRole(admin, 99L, "GUEST").andExpect(status().isNotFound());
        assertEquals("ADMIN", admin.getRoles().getFirst().getName());
    }

    @Test
    void roleChangeAppliesToExistingSession() throws Exception {
        MockHttpSession session = (MockHttpSession) login(guest, "password").andReturn().getRequest().getSession();
        mvc.perform(get("/api/user/list").session(session)).andExpect(status().isForbidden());

        // セッションが持つものとは別のインスタンスで、DB 上だけロールが変わった状態にする
        User promoted = save(2L, "GUEST");
        promoted.setRoles(admin.getRoles());
        mvc.perform(get("/api/user/list").session(session)).andExpect(status().isOk());

        save(2L, "GUEST");
        mvc.perform(get("/api/user/list").session(session)).andExpect(status().isForbidden());
    }

    @Test
    void usersAreSearchedByAddress() throws Exception {
        mvc.perform(get("/api/user/list?keyword= Steve@Mystica.jp &status=pending&role=GUEST").with(as(admin)))
                .andExpect(status().isOk());
        verify(users).search(eq("steve"), eq("pending"), eq("GUEST"), any());
    }

    @Test
    void unknownUserIsNotFound() throws Exception {
        mvc.perform(post("/api/user/99/lock").with(as(admin))).andExpect(status().isNotFound());
        mvc.perform(post("/api/user/99/enable").with(as(admin))).andExpect(status().isNotFound());
    }

    @Test
    void datesAreReturnedAsUtc() throws Exception {
        guest.setCreatedAt(LocalDateTime.of(2026, 1, 2, 3, 4, 5));

        mvc.perform(get("/api/user/list").with(as(admin)))
                .andExpect(jsonPath("$.content[0].createdAt").value("2026-01-02T03:04:05Z"))
                .andExpect(jsonPath("$.content[0].lastLoginAt").isEmpty())
                .andExpect(jsonPath("$.content[0].admin").value(false))
                .andExpect(jsonPath("$.content[1].admin").value(true));
    }

    @Test
    void registeredEmailIsRejected() throws Exception {
        when(roles.findByName("GUEST")).thenReturn(Optional.of(guest.getRoles().getFirst()));
        when(users.save(any())).thenAnswer(call -> call.getArgument(0));

        register(guest.getEmail(), "newbie").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("EMAIL_ALREADY_REGISTERED"));
        verify(users, never()).save(any());

        register("new@example.com", "Newbie").andExpect(status().isCreated())
                .andExpect(jsonPath("$.address").value("newbie@mystica.jp"));
    }

    @Test
    void usernameMustBeValidAndUnique() throws Exception {
        admin.setUsername("boss");
        when(users.findByUsername("boss")).thenReturn(Optional.of(admin));

        for (String invalid : List.of("ab", "a".repeat(31), ".steve", "steve.", "ste..ve", "ste ve", "ste@ve", "すてぃーぶ")) {
            createUsername(invalid).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("INVALID_USERNAME"));
        }
        for (String unavailable : List.of("boss", "BOSS", "postmaster")) {
            createUsername(unavailable).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error").value("USERNAME_UNAVAILABLE"));
            register("new@example.com", unavailable).andExpect(status().isConflict());
        }
        verify(users, never()).createUsername(any(), any());
    }

    @Test
    void usernameIsCreatedOnlyOnce() throws Exception {
        when(users.createUsername(guest.getEmail(), "steve_01")).thenReturn(1);
        createUsername(" Steve_01 ").andExpect(status().isOk());

        // すでに持っている場合は、1 件も更新されない
        when(users.createUsername(guest.getEmail(), "steve_01")).thenReturn(0);
        createUsername("steve_01").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("USERNAME_ALREADY_SET"));
    }

    @Test
    void displayNameCanBeChanged() throws Exception {
        for (String invalid : List.of("", "  ", "a".repeat(31))) {
            updateDisplayName(invalid).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("INVALID_DISPLAY_NAME"));
        }
        verify(users, never()).updateDisplayName(any(), any());

        updateDisplayName(" スティーブ ").andExpect(status().isOk());
        verify(users).updateDisplayName(guest.getEmail(), "スティーブ");
    }

    @Test
    void registeredEmailIsShownOnlyToAdmins() throws Exception {
        guest.setUsername("steve");

        login(guest, "password").andExpect(jsonPath("$.email").doesNotExist());
        mvc.perform(get("/api/auth/me").with(as(guest)))
                .andExpect(jsonPath("$.address").value("steve@mystica.jp"))
                .andExpect(jsonPath("$.email").doesNotExist());
        mvc.perform(get("/api/user/list").with(as(admin)))
                .andExpect(jsonPath("$.content[0].address").value("steve@mystica.jp"))
                .andExpect(jsonPath("$.content[0].email").value(guest.getEmail()));
    }

    @Test
    void onlySuccessfulLoginIsRecorded() throws Exception {
        login(guest, "wrong").andExpect(status().isUnauthorized());
        guest.setEnabled(false);
        login(guest, "password").andExpect(jsonPath("$.error").value("ACCOUNT_DISABLED"));
        guest.setEnabled(true);
        guest.setLocked(true);
        login(guest, "password").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCOUNT_LOCKED"));
        verify(users, never()).updateLastLoginAt(any(), any());

        guest.setLocked(false);
        login(guest, "password").andExpect(status().isOk());
        verify(users).updateLastLoginAt(eq(guest.getEmail()), any());
    }

    @Test
    void lockingEndsExistingSession() throws Exception {
        MockHttpSession session = (MockHttpSession) login(guest, "password").andReturn().getRequest().getSession();
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk());

        // セッションが持つものとは別のインスタンスで、DB 上だけロックされた状態にする
        save(2L, "GUEST").setLocked(true);

        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("ACCOUNT_LOCKED"));
        assertTrue(session.isInvalid());
    }

    private ResultActions changeRole(User operator, Long id, String role) throws Exception {
        return mvc.perform(put("/api/user/" + id + "/role").with(as(operator)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"%s\"}".formatted(role)));
    }

    private ResultActions createUsername(String username) throws Exception {
        return mvc.perform(post("/api/auth/me/username").with(as(guest)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"%s\"}".formatted(username)));
    }

    private ResultActions updateDisplayName(String displayName) throws Exception {
        return mvc.perform(put("/api/auth/me/display-name").with(as(guest)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"%s\"}".formatted(displayName)));
    }

    private ResultActions register(String email, String username) throws Exception {
        return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"password\",\"displayName\":\"new\",\"username\":\"%s\"}".formatted(email, username)));
    }

    private ResultActions login(User user, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(user.getEmail(), password)));
    }

    private User save(Long id, String role) {
        User user = new User(
                role + "@example.com", passwordEncoder.encode("password"), role, List.of(new Role(id, role, role))
        );
        user.setId(id);
        user.setEnabled(true);
        when(users.findById(id)).thenReturn(Optional.of(user));
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        return user;
    }

    private static RequestPostProcessor as(User user) {
        return user(new SecurityUser(user));
    }
}
