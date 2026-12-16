package com.github.n_ry.backend.dashboard;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.CustomUserDetailsService;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.config.SecurityConfig;
import com.github.n_ry.backend.dashboard.Repository.DashboardRepository;
import com.github.n_ry.backend.dashboard.controller.DashboardController;
import com.github.n_ry.backend.dashboard.dto.ActivityRow;
import com.github.n_ry.backend.dashboard.dto.ProjectTaskRow;
import com.github.n_ry.backend.dashboard.model.LoginMessage;
import com.github.n_ry.backend.dashboard.service.ActivityService;
import com.github.n_ry.backend.dashboard.service.DashboardService;
import com.github.n_ry.backend.dashboard.service.LoginMessageService;
import com.github.n_ry.backend.user.model.Role;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.user.repository.UserRepository;
import com.github.n_ry.backend.world_change.model.WorldChange;
import com.github.n_ry.backend.world_override.model.WorldOverride;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DashboardController.class)
@Import({SecurityConfig.class, RoleChecker.class, CustomUserDetailsService.class, DashboardService.class, ActivityService.class})
class DashboardTest {
    private static final ZoneId TOKYO = ZoneId.of("Asia/Tokyo");

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private UserRepository users;
    @MockitoBean
    private DashboardRepository repository;
    @MockitoBean
    private LoginMessageService messages;

    private User guest;
    private User moderator;
    private User admin;

    @BeforeEach
    void setUp() {
        guest = save(1L, "steve", "GUEST");
        moderator = save(2L, "alex", "MODERATOR");
        admin = save(3L, "boss", "ADMIN");
    }

    @Test
    void loginIsRequired() throws Exception {
        for (String path : List.of("", "/activity", "/activity/2026-12-01")) {
            mvc.perform(get("/api/dashboard" + path)).andExpect(status().isForbidden());
        }
    }

    @Test
    void tasksDependOnTheRole() throws Exception {
        when(repository.countReturnedChanges(any())).thenReturn(1L);
        when(repository.countFailedOverrides(any())).thenReturn(1L);
        when(repository.countReviewableChanges(any())).thenReturn(1L);
        when(repository.countChanges(WorldChange.Status.APPROVED)).thenReturn(1L);
        when(repository.countOverrides(WorldOverride.Status.SUBMITTED)).thenReturn(1L);
        when(repository.countOverrides(WorldOverride.Status.APPROVED)).thenReturn(1L);
        when(repository.countPendingUsers()).thenReturn(1L);

        view("", guest).andExpect(status().isOk())
                .andExpect(jsonPath("$.canOperateServer").value(false))
                .andExpect(jsonPath("$.tasks[*].type", contains("RETURNED_CHANGE", "FAILED_OVERRIDE")));
        view("", moderator)
                .andExpect(jsonPath("$.canOperateServer").value(true))
                .andExpect(jsonPath("$.tasks[*].type", contains("RETURNED_CHANGE", "FAILED_OVERRIDE", "REVIEW_CHANGE")));
        view("", admin)
                .andExpect(jsonPath("$.canOperateServer").value(true))
                .andExpect(jsonPath("$.tasks[*].type", contains(
                        "RETURNED_CHANGE", "FAILED_OVERRIDE", "REVIEW_CHANGE",
                        "MERGE_CHANGE", "REVIEW_OVERRIDE", "APPLY_OVERRIDE", "PENDING_USER"
                )));
    }

    @Test
    void projectTasksAreListedByUrgencyOfResponse() throws Exception {
        LocalDate today = LocalDate.now(TOKYO);
        when(repository.findReviewableTasks(1L)).thenReturn(List.of(
                new ProjectTaskRow(7L, "城", 30L, "塔", null, "前回の差し戻し")));
        when(repository.findPressingTasks(1L, today.plusDays(3))).thenReturn(List.of(
                new ProjectTaskRow(7L, "城", 31L, "外壁", today, null),
                new ProjectTaskRow(8L, "港", 32L, "橋", today, "直す")));

        view("", guest).andExpect(status().isOk())
                .andExpect(jsonPath("$.projectTasks[*].type", contains("REVIEW", "RETURNED", "DUE")))
                .andExpect(jsonPath("$.projectTasks[*].nodeId", contains(30, 32, 31)))
                .andExpect(jsonPath("$.projectTasks[0].projectName").value("城"));
        view("", admin).andExpect(jsonPath("$.projectTasks", hasSize(0)));
    }

    @Test
    void tasksWithoutItemsAreOmitted() throws Exception {
        when(repository.countPendingUsers()).thenReturn(2L);

        view("", admin).andExpect(jsonPath("$.tasks", hasSize(1)))
                .andExpect(jsonPath("$.tasks[0].type").value("PENDING_USER"))
                .andExpect(jsonPath("$.tasks[0].count").value(2));
    }

    @Test
    void emptyMessagePoolDoesNotBreakTheDashboard() throws Exception {
        when(messages.getRandomMessage(1)).thenReturn(List.of());
        view("", guest).andExpect(status().isOk()).andExpect(jsonPath("$.loginMessage").isEmpty());

        when(messages.getRandomMessage(1)).thenReturn(List.of(new LoginMessage("ようこそ")));
        view("", guest).andExpect(jsonPath("$.loginMessage").value("ようこそ"));
    }

    @Test
    void activityIsCountedByDayInJapan() throws Exception {
        LocalDate today = LocalDate.now(TOKYO);
        Instant midnight = today.atStartOfDay(TOKYO).toInstant();
        // 日付の変わり目をまたぐ 2 件。UTC ではどちらも同じ日になる
        when(repository.findSubmittedChanges(any(), any())).thenReturn(List.of(row(1L, midnight.minusSeconds(1))));
        when(repository.findMergedChanges(any(), any())).thenReturn(List.of(row(1L, midnight)));
        when(repository.findUploads(any(), any(), any(), anyBoolean())).thenReturn(List.of(new ActivityRow(
                5L, "map.png", "Steve", "steve", LocalDateTime.ofInstant(midnight.plusSeconds(1), ZoneId.systemDefault())
        )));

        view("/activity", guest).andExpect(status().isOk())
                .andExpect(jsonPath("$.to").value(today.toString()))
                .andExpect(jsonPath("$.from").value(today.minusYears(1).plusDays(1).toString()))
                .andExpect(jsonPath("$.days['" + today + "']").value(2))
                .andExpect(jsonPath("$.days['" + today.minusDays(1) + "']").value(1))
                .andExpect(jsonPath("$.recent[*].type", contains("FILE_UPLOADED", "CHANGE_MERGED", "CHANGE_SUBMITTED")));
    }

    @Test
    void recentActivityIsLimitedButDaysCountEverything() throws Exception {
        Instant now = Instant.now();
        when(repository.findMergedChanges(any(), any())).thenReturn(LongStream.range(0, 60)
                .mapToObj(id -> row(id, now)).toList());

        view("/activity", guest).andExpect(jsonPath("$.recent", hasSize(50)))
                .andExpect(jsonPath("$.days[*]", contains(60)));
    }

    @Test
    void onlyAdminsSeeUploadsOfEveryone() throws Exception {
        for (User viewer : List.of(guest, moderator, admin)) {
            view("/activity", viewer).andExpect(status().isOk());
            verify(repository).findUploads(any(), any(), eq(viewer.getId()), eq(viewer == admin));
        }
    }

    @Test
    void dayCoversMidnightToMidnightInJapan() throws Exception {
        Instant start = Instant.parse("2026-11-30T15:00:00Z");
        Instant end = Instant.parse("2026-12-01T15:00:00Z");
        when(repository.findAppliedOverrides(start, end)).thenReturn(List.of(row(7L, start)));

        view("/activity/2026-12-01", guest).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].type").value("WORLD_OVERRIDDEN"))
                .andExpect(jsonPath("$[0].at").value("2026-11-30T15:00:00Z"));
        view("/activity/yesterday", guest).andExpect(status().isBadRequest());
    }

    private static ActivityRow row(Long id, Instant at) {
        return new ActivityRow(id, "時計塔", "Steve", "steve", at);
    }

    private ResultActions view(String path, User viewer) throws Exception {
        return mvc.perform(get("/api/dashboard" + path).with(user(new SecurityUser(viewer))));
    }

    private User save(Long id, String username, String role) {
        User user = new User(username + "@example.com", "x", username, List.of(new Role(id, role, role)));
        user.setId(id);
        user.setUsername(username);
        user.setEnabled(true);
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        return user;
    }
}
