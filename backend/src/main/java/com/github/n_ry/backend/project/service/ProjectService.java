package com.github.n_ry.backend.project.service;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.project.dto.ProjectPerson;
import com.github.n_ry.backend.project.dto.ProjectProgress;
import com.github.n_ry.backend.project.dto.ProjectRequest;
import com.github.n_ry.backend.project.dto.ProjectResponse;
import com.github.n_ry.backend.project.model.Project;
import com.github.n_ry.backend.project.model.ProjectMember;
import com.github.n_ry.backend.project.model.ProjectMember.Role;
import com.github.n_ry.backend.project.repository.ProjectMemberRepository;
import com.github.n_ry.backend.project.repository.ProjectRepository;
import com.github.n_ry.backend.project.repository.RoadmapAssigneeRepository;
import com.github.n_ry.backend.project.repository.RoadmapDeliverableRepository;
import com.github.n_ry.backend.project.repository.RoadmapEdgeRepository;
import com.github.n_ry.backend.project.repository.RoadmapNodeRepository;
import com.github.n_ry.backend.project.repository.RoadmapScriptInputRepository;
import com.github.n_ry.backend.storage.repository.FileMetadataRepository;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProjectService {
    private final ProjectRepository projects;
    private final ProjectMemberRepository members;
    private final UserRepository users;
    private final FileMetadataRepository files;
    private final RoadmapNodeRepository nodes;
    private final RoadmapEdgeRepository edges;
    private final RoadmapScriptInputRepository scriptInputs;
    private final RoadmapAssigneeRepository assignees;
    private final RoadmapDeliverableRepository deliverables;
    private final RoadmapNotifier notifier;
    private final ProjectAccessPolicy policy;

    public ProjectService(
            ProjectRepository projects,
            ProjectMemberRepository members,
            UserRepository users,
            FileMetadataRepository files,
            RoadmapNodeRepository nodes,
            RoadmapEdgeRepository edges,
            RoadmapScriptInputRepository scriptInputs,
            RoadmapAssigneeRepository assignees,
            RoadmapDeliverableRepository deliverables,
            RoadmapNotifier notifier,
            ProjectAccessPolicy policy
    ) {
        this.projects = projects;
        this.members = members;
        this.users = users;
        this.files = files;
        this.nodes = nodes;
        this.edges = edges;
        this.scriptInputs = scriptInputs;
        this.assignees = assignees;
        this.deliverables = deliverables;
        this.notifier = notifier;
        this.policy = policy;
    }

    /** 新しい順。件数が少ないため、検索と絞り込みは画面側で行う */
    @Transactional(readOnly = true)
    public List<ProjectResponse> findAll(SecurityUser user) {
        Map<Long, List<ProjectMember>> membersByProject = members.findAllWithUser().stream()
                .collect(Collectors.groupingBy(member -> member.getProject().getId()));
        Map<Long, ProjectProgress> progressByProject = nodes.countTasks().stream()
                .collect(Collectors.toMap(ProjectProgress::projectId, Function.identity()));

        return projects.findAllNewestFirst().stream()
                .map(project -> toResponse(
                        project,
                        membersByProject.getOrDefault(project.getId(), List.of()),
                        progressByProject.getOrDefault(project.getId(), ProjectProgress.none(project.getId())),
                        user))
                .toList();
    }

    @Transactional(readOnly = true)
    public ProjectResponse find(Long id, SecurityUser user) {
        Project project = projects.findById(id).orElseThrow(ProjectService::notFound);
        return toResponse(project, members.findByProject(id), user);
    }

    @Transactional
    public ProjectResponse create(ProjectRequest request, SecurityUser user) {
        requireValid(request);

        Project project = new Project(request.name().strip(), user.getUser());
        apply(request, project);
        return toResponse(projects.saveAndFlush(project), List.of(), user);
    }

    @Transactional
    public ProjectResponse update(Long id, ProjectRequest request, SecurityUser user) {
        Project project = findForUpdate(id);
        List<ProjectMember> current = members.findByProject(id);
        require(policy.canEdit(project, current, user));
        requireValid(request);
        if (request.version() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        if (request.version() != project.getVersion()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }

        apply(request, project);
        // 更新後の version を返すため、ここで書き込む
        return toResponse(projects.saveAndFlush(project), current, user);
    }

    /** 紐づいているファイルは残す */
    @Transactional
    public void delete(Long id, SecurityUser user) {
        Project project = findForUpdate(id);
        require(policy.canAdminister(project, user));

        nodes.findByProject(id).forEach(notifier::handled);
        files.detachFromProject(id);
        deliverables.deleteByProject(id);
        assignees.deleteByProject(id);
        edges.deleteByProject(id);
        scriptInputs.deleteByProject(id);
        nodes.deleteByProject(id);
        members.deleteByProject(id);
        projects.delete(project);
    }

    // ===== 参加者 =====

    /** 追加できる人。有効なアカウントのうち、まだ参加していない人 */
    @Transactional(readOnly = true)
    public List<ProjectPerson> findCandidates(Long id, SecurityUser user) {
        Project project = projects.findById(id).orElseThrow(ProjectService::notFound);
        List<ProjectMember> current = members.findByProject(id);
        require(policy.canEdit(project, current, user));

        return users.findByEnabledTrueAndLockedFalse().stream()
                .filter(candidate -> !project.isOwner(candidate) && findMember(current, candidate.getId()).isEmpty())
                .sorted(Comparator.comparing(User::getDisplayName, String.CASE_INSENSITIVE_ORDER))
                .map(ProjectPerson::from)
                .toList();
    }

    /** 参加していなければ追加し、参加していれば役割を変える */
    @Transactional
    public ProjectResponse putMember(Long id, Long userId, Role role, SecurityUser user) {
        Project project = findForUpdate(id);
        List<ProjectMember> current = members.findByProject(id);
        Optional<ProjectMember> member = findMember(current, userId);
        require(policy.canEdit(project, current, user));
        if (role == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        // 管理者どうしで役割を変え合えないようにする
        if (role == Role.MANAGER || member.filter(ProjectMember::isManager).isPresent()) {
            require(policy.canAdminister(project, user));
        }
        if (project.isOwner(userId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }

        if (member.isPresent()) {
            member.get().setRole(role);
        } else {
            User added = users.findById(userId)
                    .filter(found -> found.isEnabled() && !found.isLocked())
                    .orElseThrow(ProjectService::notFound);
            members.save(new ProjectMember(project, added, role));
            notifier.joined(project, added, user.getUser());
        }
        return toResponse(project, members.findByProject(id), user);
    }

    /** 自分が抜けることは、誰でもできる。ロードマップの担当からも外れる */
    @Transactional
    public ProjectResponse removeMember(Long id, Long userId, SecurityUser user) {
        Project project = findForUpdate(id);
        List<ProjectMember> current = members.findByProject(id);
        Optional<ProjectMember> member = findMember(current, userId);

        if (!userId.equals(user.getUser().getId())) {
            require(policy.canEdit(project, current, user));
            if (member.filter(ProjectMember::isManager).isPresent()) {
                require(policy.canAdminister(project, user));
            }
        }

        members.delete(member.orElseThrow(ProjectService::notFound));
        assignees.deleteByProjectAndUser(id, userId);
        return toResponse(project, members.findByProject(id), user);
    }

    /** 参加者の中から選ぶ。これまでの立ち上げユーザーは管理者として残る */
    @Transactional
    public ProjectResponse changeOwner(Long id, Long userId, SecurityUser user) {
        Project project = findForUpdate(id);
        require(policy.canAdminister(project, user));
        ProjectMember successor = findMember(members.findByProject(id), userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT));
        if (!successor.getUser().isEnabled() || successor.getUser().isLocked()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }

        User previous = project.getOwner();
        project.setOwner(successor.getUser());
        members.delete(successor);
        if (previous != null) {
            members.save(new ProjectMember(project, previous, Role.MANAGER));
        }
        projects.saveAndFlush(project);
        return toResponse(project, members.findByProject(id), user);
    }

    private ProjectResponse toResponse(Project project, List<ProjectMember> members, SecurityUser user) {
        ProjectProgress progress = nodes.countTasks(project.getId())
                .orElseGet(() -> ProjectProgress.none(project.getId()));
        return toResponse(project, members, progress, user);
    }

    private ProjectResponse toResponse(
            Project project, List<ProjectMember> members, ProjectProgress progress, SecurityUser user
    ) {
        return ProjectResponse.from(
                project,
                members,
                progress,
                policy.isJoined(project, members, user),
                policy.canEdit(project, members, user),
                policy.canAdminister(project, user)
        );
    }

    private Project findForUpdate(Long id) {
        return projects.findForUpdate(id).orElseThrow(ProjectService::notFound);
    }

    private static Optional<ProjectMember> findMember(List<ProjectMember> members, Long userId) {
        return members.stream().filter(member -> member.getUser().getId().equals(userId)).findFirst();
    }

    private static void apply(ProjectRequest request, Project project) {
        String description = request.description();

        project.setName(request.name().strip());
        project.setDescription(description == null || description.isBlank() ? null : description.strip());
        project.setStatus(request.status().name());
        project.setStartDate(request.startDate());
        project.setDueDate(request.dueDate());
    }

    private static void requireValid(ProjectRequest request) {
        if (!request.isValid()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
    }

    private static void require(boolean allowed) {
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
