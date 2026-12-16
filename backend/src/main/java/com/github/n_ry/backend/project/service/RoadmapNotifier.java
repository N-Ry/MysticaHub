package com.github.n_ry.backend.project.service;

import com.github.n_ry.backend.notification.model.NotificationType;
import com.github.n_ry.backend.notification.model.NotificationType.Target;
import com.github.n_ry.backend.notification.service.NotificationEvent;
import com.github.n_ry.backend.notification.service.TargetHandledEvent;
import com.github.n_ry.backend.project.model.ProjectMember;
import com.github.n_ry.backend.project.model.RoadmapAssignee;
import com.github.n_ry.backend.project.model.RoadmapNode;
import com.github.n_ry.backend.project.repository.RoadmapAssigneeRepository;
import com.github.n_ry.backend.user.model.User;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/** タスクの提出・承認・期日を、関係する人に知らせる */
@Component
public class RoadmapNotifier {
    private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");

    private final RoadmapAssigneeRepository assignees;
    private final ApplicationEventPublisher events;

    public RoadmapNotifier(RoadmapAssigneeRepository assignees, ApplicationEventPublisher events) {
        this.assignees = assignees;
        this.events = events;
    }

    /** 立ち上げユーザーと管理者に知らせる。サイトの管理者も承認できるが、参加していないプロジェクトの分は送らない */
    void submitted(RoadmapNode node, List<ProjectMember> members, User submitter) {
        handled(node);
        send(NotificationType.TASK_SUBMITTED, node, submitter, null, Stream.concat(
                Stream.ofNullable(node.getProject().getOwner()),
                members.stream().filter(ProjectMember::isManager).map(ProjectMember::getUser)));
    }

    /** @param submitter 差し戻すと項目には残らないため、操作の前に控えたもの。担当から外れていても届ける */
    void reviewed(RoadmapNode node, User submitter, User reviewer) {
        handled(node);
        send(node.isDone() ? NotificationType.TASK_APPROVED : NotificationType.TASK_RETURNED,
                node, reviewer, node.getReviewComment(),
                Stream.concat(Stream.ofNullable(submitter), assigneesOf(node)));
    }

    /** 取り下げや削除で、対応が要らなくなった */
    void handled(RoadmapNode node) {
        events.publishEvent(new TargetHandledEvent(Target.TASK, node.getId()));
    }

    @Scheduled(cron = "0 0 9 * * *", zone = "Asia/Tokyo")
    @Transactional(readOnly = true)
    public void remindDueTomorrow() {
        assignees.findUnsubmittedDueOn(LocalDate.now(ZONE).plusDays(1)).forEach(assignee -> send(
                NotificationType.TASK_DUE_SOON, assignee.getNode(), null, null, Stream.of(assignee.getUser())));
    }

    private Stream<User> assigneesOf(RoadmapNode node) {
        return assignees.findByProject(node.getProject().getId()).stream()
                .filter(assignee -> Objects.equals(assignee.getNode().getId(), node.getId()))
                .map(RoadmapAssignee::getUser);
    }

    private void send(NotificationType type, RoadmapNode node, User actor, String detail, Stream<User> recipients) {
        recipients.map(User::getId).distinct().forEach(recipientId -> events.publishEvent(NotificationEvent.toTaskUser(
                type, recipientId, node.getProject().getId(), node.getId(), node.getTitle(), actor, detail)));
    }
}
