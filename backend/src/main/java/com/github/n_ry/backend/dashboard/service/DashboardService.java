package com.github.n_ry.backend.dashboard.service;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.dashboard.Repository.DashboardRepository;
import com.github.n_ry.backend.dashboard.dto.DashboardProjectTask;
import com.github.n_ry.backend.dashboard.dto.DashboardResponse;
import com.github.n_ry.backend.dashboard.dto.DashboardTask;
import com.github.n_ry.backend.dashboard.dto.DashboardTask.Type;
import com.github.n_ry.backend.dashboard.model.LoginMessage;
import com.github.n_ry.backend.world_change.model.WorldChange;
import com.github.n_ry.backend.world_override.model.WorldOverride;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

@Service
public class DashboardService {
    /** 期日が近いとみなす日数 */
    private static final int DUE_SOON_DAYS = 3;

    private final LoginMessageService messageService;
    private final DashboardRepository repository;
    private final RoleChecker roles;

    public DashboardService(LoginMessageService messageService, DashboardRepository repository, RoleChecker roles) {
        this.messageService = messageService;
        this.repository = repository;
        this.roles = roles;
    }

    public DashboardResponse getDashboard(SecurityUser user) {
        String message = messageService.getRandomMessage(1).stream()
                .findFirst()
                .map(LoginMessage::getMessage)
                .orElse(null);

        return new DashboardResponse(message, findTasks(user), findProjectTasks(user), roles.hasRole(user, "MODERATOR"));
    }

    /** 差し戻されたタスクは、期日が近くても差し戻しとして 1 回だけ含める */
    private List<DashboardProjectTask> findProjectTasks(SecurityUser user) {
        Long userId = user.getUser().getId();
        LocalDate until = LocalDate.now(ActivityService.ZONE).plusDays(DUE_SOON_DAYS);

        return Stream.concat(
                repository.findReviewableTasks(userId).stream()
                        .map(row -> row.toTask(DashboardProjectTask.Type.REVIEW)),
                repository.findPressingTasks(userId, until).stream()
                        .map(row -> row.toTask(row.reviewComment() == null
                                ? DashboardProjectTask.Type.DUE
                                : DashboardProjectTask.Type.RETURNED))
        ).sorted(Comparator.comparing(DashboardProjectTask::type)).toList();
    }

    private List<DashboardTask> findTasks(SecurityUser user) {
        Long userId = user.getUser().getId();
        List<DashboardTask> tasks = new ArrayList<>();

        tasks.add(new DashboardTask(Type.RETURNED_CHANGE, repository.countReturnedChanges(userId)));
        tasks.add(new DashboardTask(Type.FAILED_OVERRIDE, repository.countFailedOverrides(userId)));

        // SecurityConfig で、その操作を許している役割にだけ知らせる
        if (roles.hasRole(user, "MODERATOR")) {
            tasks.add(new DashboardTask(Type.REVIEW_CHANGE, repository.countReviewableChanges(userId)));
        }
        if (roles.hasRole(user, "ADMIN")) {
            tasks.add(new DashboardTask(Type.MERGE_CHANGE, repository.countChanges(WorldChange.Status.APPROVED)));
            tasks.add(new DashboardTask(Type.REVIEW_OVERRIDE, repository.countOverrides(WorldOverride.Status.SUBMITTED)));
            tasks.add(new DashboardTask(Type.APPLY_OVERRIDE, repository.countOverrides(WorldOverride.Status.APPROVED)));
            tasks.add(new DashboardTask(Type.PENDING_USER, repository.countPendingUsers()));
        }

        return tasks.stream().filter(task -> task.count() > 0).toList();
    }
}
