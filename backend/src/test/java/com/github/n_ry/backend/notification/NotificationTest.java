package com.github.n_ry.backend.notification;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.CustomUserDetailsService;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.config.SecurityConfig;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.notification.controller.NotificationController;
import com.github.n_ry.backend.notification.model.Notification;
import com.github.n_ry.backend.notification.model.NotificationType;
import com.github.n_ry.backend.notification.model.NotificationType.Target;
import com.github.n_ry.backend.notification.repository.NotificationRepository;
import com.github.n_ry.backend.notification.service.NotificationEvent;
import com.github.n_ry.backend.notification.service.NotificationListener;
import com.github.n_ry.backend.notification.service.NotificationService;
import com.github.n_ry.backend.notification.service.TargetHandledEvent;
import com.github.n_ry.backend.user.model.Role;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
@EnableTransactionManagement
@Import({SecurityConfig.class, RoleChecker.class, CustomUserDetailsService.class,
        NotificationService.class, NotificationListener.class})
class NotificationTest {
    @Autowired
    private MockMvc mvc;
    @Autowired
    private ApplicationEventPublisher events;
    @MockitoBean
    private NotificationRepository repository;
    @MockitoBean
    private UserRepository users;
    @MockitoBean
    private PlatformTransactionManager transactionManager;

    private User guest;
    private User moderator;
    private User admin;

    @BeforeEach
    void setUp() {
        guest = save(1L, "GUEST");
        moderator = save(2L, "MODERATOR");
        admin = save(3L, "ADMIN");
        when(users.findByEnabledTrueAndLockedFalse()).thenReturn(List.of(guest, moderator, admin));
    }

    @Test
    void loginIsRequired() throws Exception {
        mvc.perform(get("/api/notifications")).andExpect(status().isForbidden());
        mvc.perform(get("/api/notifications/unread-count")).andExpect(status().isForbidden());
        mvc.perform(post("/api/notifications/1/read")).andExpect(status().isForbidden());
        mvc.perform(post("/api/notifications/read-all?lastId=1")).andExpect(status().isForbidden());
        verifyNoInteractions(repository);
    }

    @Test
    void everyRoleSeesOnlyOwnNotifications() throws Exception {
        for (User viewer : List.of(guest, moderator, admin)) {
            when(repository.findByRecipientIdAndTypeInOrderByIdDesc(eq(viewer.getId()), any(), any())).thenReturn(List.of(
                    new Notification(viewer.getId(), NotificationType.CHANGE_RETURNED, 12L, null, "時計塔", "alex", "屋根")));
            when(repository.countByRecipientIdAndTypeInAndReadAtIsNull(eq(viewer.getId()), any())).thenReturn(4L);

            mvc.perform(get("/api/notifications").with(user(new SecurityUser(viewer)))).andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].type").value("CHANGE_RETURNED"))
                    .andExpect(jsonPath("$[0].targetId").value(12))
                    .andExpect(jsonPath("$[0].read").value(false));
            mvc.perform(get("/api/notifications/unread-count").with(user(new SecurityUser(viewer))))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(4));
            mvc.perform(post("/api/notifications/9/read").with(user(new SecurityUser(viewer))))
                    .andExpect(status().isNoContent());
            mvc.perform(post("/api/notifications/read-all?lastId=9").with(user(new SecurityUser(viewer))))
                    .andExpect(status().isNoContent());

            verify(repository).markRead(eq(9L), eq(viewer.getId()), any());
            verify(repository).markReadUpTo(eq(9L), eq(viewer.getId()), any());
        }
    }

    @Test
    void hidesNotificationsAboveCurrentRole() throws Exception {
        mvc.perform(get("/api/notifications/unread-count").with(user(new SecurityUser(moderator))));

        verify(repository).countByRecipientIdAndTypeInAndReadAtIsNull(eq(2L), argThat((Collection<String> types) ->
                types.contains("CHANGE_SUBMITTED") && types.contains("CHANGE_MERGED") && !types.contains("USER_REGISTERED")));
    }

    @Test
    void roleNotificationsReachHigherRolesButNotTheActor() {
        // ワールドの処理と同じく、トランザクションの外から送る
        events.publishEvent(NotificationEvent.toRole(NotificationType.CHANGE_SUBMITTED, 12L, "時計塔", guest));
        assertEquals(List.of(2L, 3L), savedRecipients());
    }

    @Test
    void backupFailureReachesAdminsOnly() {
        events.publishEvent(NotificationEvent.ofServer(NotificationType.BACKUP_FAILED, WorldErrorCode.NO_SPACE));
        assertEquals(List.of(3L), savedRecipients());
    }

    @Test
    void ownActionsAreNotNotified() {
        events.publishEvent(NotificationEvent.toUser(NotificationType.CHANGE_CANCELLED, guest, 12L, "時計塔", guest, null));
        assertEquals(List.of(), savedRecipients());
    }

    @Test
    void handlingClearsOnlyRequestsForAction() {
        events.publishEvent(new TargetHandledEvent(Target.CHANGE, 12L));
        verify(repository).markTargetRead(eq(12L), eq(List.of("CHANGE_SUBMITTED", "CHANGE_READY")), any());
    }

    @Test
    void handlingTaskClearsReviewRequestsAndReminders() {
        events.publishEvent(new TargetHandledEvent(Target.TASK, 12L));
        verify(repository).markTargetRead(eq(12L), eq(List.of("TASK_SUBMITTED", "TASK_DUE_SOON")), any());
    }

    @Test
    void taskNotificationKeepsItsProject() throws Exception {
        when(repository.findByRecipientIdAndTypeInOrderByIdDesc(eq(1L), any(), any())).thenReturn(List.of(
                new Notification(1L, NotificationType.TASK_RETURNED, 12L, 7L, "外壁", "alex", "屋根")));

        mvc.perform(get("/api/notifications").with(user(new SecurityUser(guest)))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].targetId").value(12))
                .andExpect(jsonPath("$[0].projectId").value(7));
    }

    @Test
    void failureDoesNotReachTheOriginalOperation() {
        when(repository.saveAll(any())).thenThrow(new IllegalStateException("DB に接続できません"));
        assertDoesNotThrow(() -> events.publishEvent(
                NotificationEvent.toUser(NotificationType.CHANGE_MERGED, guest, 12L, "時計塔", null, null)));
    }

    @SuppressWarnings("unchecked")
    private List<Long> savedRecipients() {
        ArgumentCaptor<Iterable<Notification>> saved = ArgumentCaptor.forClass(Iterable.class);
        verify(repository).saveAll(saved.capture());
        return ((List<Notification>) saved.getValue()).stream().map(Notification::getRecipientId).toList();
    }

    private User save(long id, String roleName) {
        Role role = new Role();
        role.setName(roleName);
        User user = new User(id + "@example.com", "x", "user" + id, List.of(role));
        ReflectionTestUtils.setField(user, "id", id);
        user.setEnabled(true);
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        return user;
    }
}
