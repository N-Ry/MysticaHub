package com.github.n_ry.backend.user.controller;

import com.github.n_ry.backend.auth.controller.AuthController;
import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.AuthService;
import com.github.n_ry.backend.auth.service.CustomUserDetailsService;
import com.github.n_ry.backend.config.SecurityConfig;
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
        when(users.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(guest, admin)));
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
    void adminsCannotLockThemselves() throws Exception {
        mvc.perform(post("/api/user/1/lock").with(as(admin))).andExpect(status().isConflict());
        verify(users, never()).updateLocked(any(), anyBoolean());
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
