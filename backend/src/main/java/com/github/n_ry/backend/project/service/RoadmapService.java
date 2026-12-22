package com.github.n_ry.backend.project.service;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.project.dto.ProjectPerson;
import com.github.n_ry.backend.project.dto.RoadmapNodeRequest;
import com.github.n_ry.backend.project.dto.RoadmapPosition;
import com.github.n_ry.backend.project.dto.RoadmapResponse;
import com.github.n_ry.backend.project.dto.RoadmapReviewRequest;
import com.github.n_ry.backend.project.model.Project;
import com.github.n_ry.backend.project.model.ProjectMember;
import com.github.n_ry.backend.project.model.RoadmapAssignee;
import com.github.n_ry.backend.project.model.RoadmapEdge;
import com.github.n_ry.backend.project.model.RoadmapNode;
import com.github.n_ry.backend.project.model.RoadmapNode.Status;
import com.github.n_ry.backend.project.model.RoadmapNode.Type;
import com.github.n_ry.backend.project.model.RoadmapFileType;
import com.github.n_ry.backend.project.model.RoadmapScriptInput;
import com.github.n_ry.backend.project.repository.ProjectMemberRepository;
import com.github.n_ry.backend.project.repository.ProjectRepository;
import com.github.n_ry.backend.project.repository.RoadmapAssigneeRepository;
import com.github.n_ry.backend.project.repository.RoadmapEdgeRepository;
import com.github.n_ry.backend.project.repository.RoadmapNodeRepository;
import com.github.n_ry.backend.storage.model.FileMetadata;
import com.github.n_ry.backend.user.model.User;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * ロードマップの項目と順番。1 つ変えると後ろの項目の状態も変わるため、変更した後は全体を返す。
 * 変更は ProjectRepository.findForUpdate で 1 つずつ行い、同時に足された順番が合わさって循環することを防ぐ。
 */
@Service
public class RoadmapService {
    /** 実行中にバックエンドが止まると終了を記録できないため、これより長く続いていれば、もう一度実行できるようにする */
    private static final Duration SCRIPT_TIMEOUT = Duration.ofMinutes(10);

    /** 始めた実行。version は出力するファイルのバージョン、seriesId は前の出力の版のまとまり（無ければ null） */
    record ScriptJob(
            RoadmapScript script, List<RoadmapScript.Input> inputs,
            String title, int version, Long seriesId, Project project, Instant startedAt
    ) {}

    private record InputFiles(RoadmapScriptInput input, List<Long> fileIds) {}

    private final ProjectRepository projects;
    private final ProjectMemberRepository members;
    private final RoadmapNodeRepository nodes;
    private final RoadmapEdgeRepository edges;
    private final RoadmapAssigneeRepository assignees;
    private final RoadmapScriptInputs scriptInputs;
    private final RoadmapDeliverables deliverables;
    private final RoadmapNotifier notifier;
    private final ProjectAccessPolicy policy;

    public RoadmapService(
            ProjectRepository projects,
            ProjectMemberRepository members,
            RoadmapNodeRepository nodes,
            RoadmapEdgeRepository edges,
            RoadmapAssigneeRepository assignees,
            RoadmapScriptInputs scriptInputs,
            RoadmapDeliverables deliverables,
            RoadmapNotifier notifier,
            ProjectAccessPolicy policy
    ) {
        this.projects = projects;
        this.members = members;
        this.nodes = nodes;
        this.edges = edges;
        this.assignees = assignees;
        this.scriptInputs = scriptInputs;
        this.deliverables = deliverables;
        this.notifier = notifier;
        this.policy = policy;
    }

    @Transactional(readOnly = true)
    public RoadmapResponse find(Long projectId, SecurityUser user) {
        Project project = projects.findById(projectId).orElseThrow(RoadmapService::notFound);
        return toResponse(project, members.findByProject(projectId), user);
    }

    // ===== 項目 =====

    @Transactional
    public RoadmapResponse addNode(Long projectId, RoadmapNodeRequest request, SecurityUser user) {
        Project project = findForUpdate(projectId);
        List<ProjectMember> current = requireEditor(project, user);
        requireValid(request.type() != null && request.isValid(request.type())
                && request.position() != null && request.position().isValid());

        RoadmapNode node = new RoadmapNode(project, request.type());
        node.setX(request.position().x());
        node.setY(request.position().y());
        apply(request, node);
        nodes.save(node);
        scriptInputs.update(node, request.inputs());
        assign(node, request.assigneeIds(), List.of(), project, current, user);
        return finish(project, current, user);
    }

    @Transactional
    public RoadmapResponse updateNode(Long projectId, Long nodeId, RoadmapNodeRequest request, SecurityUser user) {
        Project project = findForUpdate(projectId);
        List<ProjectMember> current = requireEditor(project, user);
        RoadmapNode node = findNode(projectId, nodeId);
        requireValid(request.isValid(node.type()) && request.version() != null);
        if (request.version() != node.getVersion()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }

        apply(request, node);
        scriptInputs.update(node, request.inputs());
        node.setVersion(node.getVersion() + 1);
        List<RoadmapAssignee> assigned = assignees.findByProject(projectId).stream()
                .filter(assignee -> assignee.getNode().getId().equals(nodeId))
                .toList();
        assign(node, request.assigneeIds(), assigned, project, current, user);
        return finish(project, current, user);
    }

    @Transactional
    public RoadmapResponse deleteNode(Long projectId, Long nodeId, SecurityUser user) {
        Project project = findForUpdate(projectId);
        List<ProjectMember> current = requireEditor(project, user);
        RoadmapNode node = findNode(projectId, nodeId);

        edges.deleteAll(edges.findByProject(projectId).stream()
                .filter(edge -> edge.getSource().getId().equals(nodeId) || edge.getTarget().getId().equals(nodeId))
                .toList());
        assignees.deleteAll(assignees.findByProject(projectId).stream()
                .filter(assignee -> assignee.getNode().getId().equals(nodeId))
                .toList());
        scriptInputs.removeAll(node);
        deliverables.removeAll(node);
        nodes.delete(node);
        if (nodeId.equals(project.getCompletionNodeId())) {
            project.clearCompletionNode();
        }
        notifier.handled(node);
        return finish(project, current, user);
    }

    /** 動かしている間に削除された項目は無視する */
    @Transactional
    public void moveNodes(Long projectId, List<RoadmapPosition> positions, SecurityUser user) {
        Project project = findForUpdate(projectId);
        requireEditor(project, user);
        requireValid(positions.stream().allMatch(
                position -> position != null && position.id() != null && position.isValid()));

        Map<Long, RoadmapNode> byId = nodes.findByProject(projectId).stream()
                .collect(Collectors.toMap(RoadmapNode::getId, Function.identity()));
        for (RoadmapPosition position : positions) {
            RoadmapNode node = byId.get(position.id());
            if (node != null) {
                node.setX(position.x());
                node.setY(position.y());
            }
        }
    }

    /** 前の項目が終わっていなくても、着手は止めない */
    @Transactional
    public RoadmapResponse changeStatus(Long projectId, Long nodeId, Status status, SecurityUser user) {
        Project project = findForUpdate(projectId);
        List<ProjectMember> current = members.findByProject(projectId);
        RoadmapNode node = findNode(projectId, nodeId);
        require(canChangeStatus(project, current, node, user));

        // タスクの完了には成果物の承認が要るため、ここでは受け付けない
        Status other = node.type() == Type.TASK ? Status.IN_PROGRESS : Status.DONE;
        requireValid(status == Status.TODO || status == other);
        if (node.type() == Type.TASK) {
            requireState(isInWork(node));
        }

        node.changeStatus(status);
        return finish(project, current, user);
    }

    // ===== 成果物と承認 =====

    @Transactional
    public RoadmapResponse addDeliverable(Long projectId, Long nodeId, Long fileId, SecurityUser user) {
        requireValid(fileId != null);
        return changeWork(projectId, nodeId, user, node -> {
            requireState(isInWork(node));
            deliverables.add(node, fileId, user);
        });
    }

    @Transactional
    public RoadmapResponse removeDeliverable(Long projectId, Long nodeId, Long deliverableId, SecurityUser user) {
        return changeWork(projectId, nodeId, user, node -> {
            requireState(isInWork(node));
            deliverables.remove(node, deliverableId);
        });
    }

    /** 確認する人が開けるよう、成果物はすべて公開され、タグと拡張子の条件を満たす必要がある */
    @Transactional
    public RoadmapResponse submit(Long projectId, Long nodeId, SecurityUser user) {
        return changeWork(projectId, nodeId, user, node -> {
            requireState(node.status() == Status.IN_PROGRESS && deliverables.confirmReady(node));
            node.submit(user.getUser());
            notifier.submitted(node, members.findByProject(projectId), user.getUser());
        });
    }

    @Transactional
    public RoadmapResponse withdraw(Long projectId, Long nodeId, SecurityUser user) {
        return changeWork(projectId, nodeId, user, node -> {
            requireState(node.status() == Status.IN_REVIEW);
            node.withdraw();
            notifier.handled(node);
        });
    }

    /** 少人数で進めるプロジェクトのため、自分が提出したタスクも承認できる */
    @Transactional
    public RoadmapResponse review(Long projectId, Long nodeId, RoadmapReviewRequest request, SecurityUser user) {
        Project project = findForUpdate(projectId);
        List<ProjectMember> current = requireEditor(project, user);
        RoadmapNode node = findNode(projectId, nodeId);
        requireValid(request.isValid());
        requireState(node.status() == Status.IN_REVIEW && request.submittedAt().equals(node.getSubmittedAt()));

        User submitter = node.getSubmittedBy();
        if (request.approved()) {
            requireState(deliverables.confirmReady(node));
            node.approve(user.getUser());
        } else {
            node.sendBack(user.getUser(), request.comment().strip());
        }
        notifier.reviewed(node, submitter, user.getUser());
        return finish(project, current, user);
    }

    @Transactional
    public RoadmapResponse reopen(Long projectId, Long nodeId, SecurityUser user) {
        Project project = findForUpdate(projectId);
        List<ProjectMember> current = requireEditor(project, user);
        RoadmapNode node = findNode(projectId, nodeId);
        requireState(node.type() == Type.TASK && node.isDone());

        node.reopen();
        return finish(project, current, user);
    }

    /** 担当者もできる、タスクの変更 */
    private RoadmapResponse changeWork(Long projectId, Long nodeId, SecurityUser user, Consumer<RoadmapNode> change) {
        Project project = findForUpdate(projectId);
        List<ProjectMember> current = members.findByProject(projectId);
        RoadmapNode node = findNode(projectId, nodeId);
        require(canChangeStatus(project, current, node, user));
        requireValid(node.type() == Type.TASK);

        change.accept(node);
        return finish(project, current, user);
    }

    /** 確認している間に中身が変わらないよう、提出してからは成果物や状態を変えられない */
    private static boolean isInWork(RoadmapNode node) {
        return node.status() == Status.TODO || node.status() == Status.IN_PROGRESS;
    }

    // ===== スクリプト =====

    /** 実行する人が見られるかに関わらず、出力から中身が漏れないよう、入力は公開されているファイルに限る */
    @Transactional
    public ScriptJob startScript(Long projectId, Long nodeId, SecurityUser user) {
        Project project = findForUpdate(projectId);
        requireEditor(project, user);
        RoadmapNode node = findNode(projectId, nodeId);
        requireValid(node.type() == Type.SCRIPT);

        List<RoadmapEdge> currentEdges = edges.findByProject(projectId);
        Map<Long, List<InputFiles>> inputsByNode = findInputFiles(
                scriptInputs.findByNode(projectId), currentEdges, deliverables.findByNode(projectId, user));
        RoadmapGraph graph = new RoadmapGraph(nodes.findByProject(projectId), currentEdges, findUnfilled(inputsByNode));
        List<InputFiles> inputFiles = inputsByNode.getOrDefault(nodeId, List.of());
        requireState(canRun(node, graph, inputFiles));

        List<RoadmapScript.Input> inputs = inputFiles.stream()
                .map(input -> new RoadmapScript.Input(
                        input.input().getName(),
                        deliverables.findFilesInOrder(input.fileIds()).stream().map(RoadmapService::toScriptFile).toList()))
                .toList();
        node.startRun(user.getUser(), toFileIds(inputFiles));
        return new ScriptJob(
                RoadmapScript.valueOf(node.getScript()), inputs,
                node.getTitle(), deliverables.nextVersion(node), deliverables.previousSeries(node), project,
                node.getRanAt());
    }

    @Transactional
    public RoadmapResponse finishScript(
            Long projectId, Long nodeId, ScriptJob job, FileMetadata file, SecurityUser user
    ) {
        return endScript(projectId, nodeId, job, user, node -> {
            deliverables.replace(node, file);
            node.changeStatus(Status.DONE);
        });
    }

    @Transactional
    public RoadmapResponse failScript(Long projectId, Long nodeId, ScriptJob job, SecurityUser user) {
        return endScript(projectId, nodeId, job, user, RoadmapNode::failRun);
    }

    private RoadmapResponse endScript(
            Long projectId, Long nodeId, ScriptJob job, SecurityUser user, Consumer<RoadmapNode> change
    ) {
        Project project = findForUpdate(projectId);
        RoadmapNode node = findNode(projectId, nodeId);
        // 時間がかかっている間に、ほかの人がもう一度実行していた
        requireState(node.status() == Status.IN_PROGRESS && job.startedAt().equals(node.getRanAt()));

        change.accept(node);
        return finish(project, members.findByProject(projectId), user);
    }

    private static RoadmapScript.File toScriptFile(FileMetadata file) {
        return new RoadmapScript.File(
                file.getName(), file.getVersion(),
                file.getUser() == null ? null : file.getUser().getDisplayName(),
                file.getTags() == null ? List.of() : List.copyOf(file.getTags()));
    }

    /** 線は、つなぐ項目の条件が入力の条件に合う場合だけ引ける。項目の条件を満たすファイルなら、入力にも使える */
    private static Map<Long, List<InputFiles>> findInputFiles(
            Map<Long, List<RoadmapScriptInput>> inputsByNode, List<RoadmapEdge> edges,
            Map<Long, List<RoadmapResponse.Deliverable>> deliverablesByNode
    ) {
        return inputsByNode.entrySet().stream().collect(Collectors.toMap(
                Map.Entry::getKey, entry -> findInputFiles(entry.getValue(), edges, deliverablesByNode)));
    }

    private static Set<Long> findUnfilled(Map<Long, List<InputFiles>> inputsByNode) {
        return inputsByNode.entrySet().stream()
                .filter(entry -> !entry.getValue().stream()
                        .allMatch(input -> input.input().isFilledBy(input.fileIds().size())))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    private static List<InputFiles> findInputFiles(
            List<RoadmapScriptInput> inputs, List<RoadmapEdge> edges,
            Map<Long, List<RoadmapResponse.Deliverable>> deliverablesByNode
    ) {
        return inputs.stream()
                .map(input -> new InputFiles(input, edges.stream()
                        .filter(edge -> isConnectedTo(edge, input))
                        .map(edge -> edge.getSource().getId())
                        .sorted()
                        .flatMap(id -> deliverablesByNode.getOrDefault(id, List.of()).stream())
                        .filter(RoadmapResponse.Deliverable::usable)
                        .map(RoadmapResponse.Deliverable::fileId)
                        .distinct()
                        .toList()))
                .toList();
    }

    private static boolean isConnectedTo(RoadmapEdge edge, RoadmapScriptInput input) {
        return edge.getInput() != null && edge.getInput().getId().equals(input.getId());
    }

    private static List<Long> toFileIds(List<InputFiles> inputs) {
        return inputs.stream().flatMap(input -> input.fileIds().stream()).distinct().toList();
    }

    private static boolean canRun(RoadmapNode node, RoadmapGraph graph, List<InputFiles> inputs) {
        boolean running = node.status() == Status.IN_PROGRESS
                && node.getRanAt().isAfter(Instant.now().minus(SCRIPT_TIMEOUT));
        return !running && !inputs.isEmpty() && graph.isFilled(node.getId()) && graph.arePredecessorsDone(node.getId());
    }

    private static RoadmapResponse.Script toScript(
            RoadmapNode node, RoadmapGraph graph, List<InputFiles> inputs, boolean canEdit
    ) {
        boolean changed = node.getRunInputIds() != null
                && !Set.copyOf(node.getRunInputIds()).equals(Set.copyOf(toFileIds(inputs)));
        return new RoadmapResponse.Script(
                RoadmapScript.valueOf(node.getScript()),
                canEdit && canRun(node, graph, inputs),
                node.isDone() && changed,
                Boolean.TRUE.equals(node.getRunFailed()),
                toPerson(node.getRanBy()),
                node.getRanAt());
    }

    private static RoadmapResponse.Input toInput(InputFiles files) {
        RoadmapScriptInput input = files.input();
        return new RoadmapResponse.Input(
                input.getId(), input.getName(), input.getTags(), input.getExtensions(),
                input.getFileCount(), files.fileIds());
    }

    // ===== 順番 =====

    /**
     * 1 つの項目は、同じ target の 1 つの入力にだけつなげる。別の入力につなぐと、そちらへ移す。
     *
     * @param inputId target に入力があるときだけ必要
     */
    @Transactional
    public RoadmapResponse addEdge(
            Long projectId, Long sourceId, Long targetId, Long inputId, SecurityUser user
    ) {
        Project project = findForUpdate(projectId);
        List<ProjectMember> current = requireEditor(project, user);
        requireValid(sourceId != null && targetId != null);
        RoadmapNode source = findNode(projectId, sourceId);
        RoadmapNode target = findNode(projectId, targetId);

        requireValid(inputId == null
                ? target.type() != Type.SCRIPT
                : target.type() == Type.SCRIPT || target.type() == Type.MILESTONE);
        // 画面を開いた後に、マイルストーンに入力が設定されていた
        requireState(inputId != null || !scriptInputs.findByNode(projectId).containsKey(targetId));

        // 完了の項目の後には、何も続けられない
        requireState(!sourceId.equals(project.getCompletionNodeId()));

        List<RoadmapEdge> currentEdges = edges.findByProject(projectId);
        requireState(!new RoadmapGraph(nodes.findByProject(projectId), currentEdges, Set.of())
                .wouldLoop(sourceId, targetId));
        RoadmapScriptInput input = inputId == null ? null : findInput(projectId, targetId, inputId);
        if (input != null) {
            long others = currentEdges.stream()
                    .filter(edge -> isConnectedTo(edge, input) && !edge.getSource().getId().equals(sourceId))
                    .count();
            requireState(input.accepts(RoadmapDeliverables.fileTypeOf(source)) && input.hasRoomFor(others + 1));
        }

        currentEdges.stream()
                .filter(edge -> edge.getSource().getId().equals(sourceId) && edge.getTarget().getId().equals(targetId))
                .findFirst()
                .ifPresentOrElse(
                        edge -> edge.setInput(input),
                        () -> edges.save(new RoadmapEdge(source, target, input)));
        return finish(project, current, user);
    }

    private RoadmapScriptInput findInput(Long projectId, Long nodeId, Long inputId) {
        return scriptInputs.findByNode(projectId).getOrDefault(nodeId, List.of()).stream()
                .filter(input -> input.getId().equals(inputId))
                .findFirst()
                .orElseThrow(RoadmapService::notFound);
    }

    /** 先にほかの人が外していても、結果は同じため成功とする */
    @Transactional
    public RoadmapResponse deleteEdge(Long projectId, Long edgeId, SecurityUser user) {
        Project project = findForUpdate(projectId);
        List<ProjectMember> current = requireEditor(project, user);

        edges.findByProject(projectId).stream()
                .filter(edge -> edge.getId().equals(edgeId))
                .findFirst()
                .ifPresent(edges::delete);
        return finish(project, current, user);
    }

    // ===== プロジェクトの完了 =====

    /**
     * 完了すると、プロジェクトも完了になる項目を決める。後には何も続けられないため、次の項目への線は外す。
     *
     * @param nodeId 決めていない状態に戻すなら null。プロジェクトの状態は変えない
     */
    @Transactional
    public RoadmapResponse setCompletionNode(Long projectId, Long nodeId, SecurityUser user) {
        Project project = findForUpdate(projectId);
        List<ProjectMember> current = requireEditor(project, user);

        if (nodeId == null) {
            project.clearCompletionNode();
        } else {
            project.setCompletionNodeId(findNode(projectId, nodeId).getId());
            edges.deleteAll(edges.findByProject(projectId).stream()
                    .filter(edge -> edge.getSource().getId().equals(nodeId))
                    .toList());
        }
        return finish(project, current, user);
    }

    /** 変更した後に呼ぶ。マイルストーンの達成は保存していないため、完了の項目が終わったかを毎回確かめる */
    private RoadmapResponse finish(Project project, List<ProjectMember> members, SecurityUser user) {
        Long completionNodeId = project.getCompletionNodeId();
        if (completionNodeId != null) {
            List<RoadmapEdge> currentEdges = edges.findByProject(project.getId());
            Map<Long, List<InputFiles>> inputsByNode = findInputFiles(
                    scriptInputs.findByNode(project.getId()), currentEdges,
                    deliverables.findByNode(project.getId(), user));
            project.updateCompletion(new RoadmapGraph(
                    nodes.findByProject(project.getId()), currentEdges, findUnfilled(inputsByNode)
            ).isDone(completionNodeId));
        }
        return toResponse(project, members, user);
    }

    private RoadmapResponse toResponse(Project project, List<ProjectMember> members, SecurityUser user) {
        List<RoadmapNode> currentNodes = nodes.findByProject(project.getId());
        List<RoadmapEdge> currentEdges = edges.findByProject(project.getId());
        Map<Long, List<RoadmapAssignee>> assigneesByNode = assignees.findByProject(project.getId()).stream()
                .collect(Collectors.groupingBy(assignee -> assignee.getNode().getId()));
        Map<Long, List<RoadmapResponse.Deliverable>> deliverablesByNode =
                deliverables.findByNode(project.getId(), user);
        Map<Long, List<InputFiles>> inputsByNode =
                findInputFiles(scriptInputs.findByNode(project.getId()), currentEdges, deliverablesByNode);
        RoadmapGraph graph = new RoadmapGraph(currentNodes, currentEdges, findUnfilled(inputsByNode));
        boolean canEdit = policy.canEdit(project, members, user);

        return new RoadmapResponse(
                currentNodes.stream()
                        .map(node -> toResponse(
                                node, graph,
                                assigneesByNode.getOrDefault(node.getId(), List.of()),
                                deliverablesByNode.getOrDefault(node.getId(), List.of()),
                                inputsByNode.getOrDefault(node.getId(), List.of()),
                                canEdit, user))
                        .toList(),
                currentEdges.stream()
                        .map(edge -> new RoadmapResponse.Edge(
                                edge.getId(), edge.getSource().getId(), edge.getTarget().getId(),
                                edge.getInput() == null ? null : edge.getInput().getId()))
                        .toList(),
                project.getCompletionNodeId(),
                project.getStatus(),
                canEdit
        );
    }

    private static RoadmapResponse.Node toResponse(
            RoadmapNode node, RoadmapGraph graph, List<RoadmapAssignee> assigned,
            List<RoadmapResponse.Deliverable> deliverables, List<InputFiles> inputs,
            boolean canEdit, SecurityUser user
    ) {
        RoadmapFileType fileType = RoadmapDeliverables.fileTypeOf(node);
        boolean isSelfAssigned = assigned.stream().anyMatch(assignee -> isSelf(assignee, user));

        return new RoadmapResponse.Node(
                node.getId(),
                node.type(),
                graph.isDone(node.getId()) ? Status.DONE : node.status(),
                node.getTitle(),
                node.getDescription(),
                node.getDueDate(),
                node.getX(),
                node.getY(),
                node.getCompletedAt(),
                node.getVersion(),
                assigned.stream().map(assignee -> ProjectPerson.from(assignee.getUser())).toList(),
                graph.isWaiting(node.getId()),
                canChangeStatus(node, canEdit, isSelfAssigned),
                node.getRequiredTags(),
                fileType == null ? List.of() : fileType.extensions(),
                deliverables,
                inputs.stream().map(RoadmapService::toInput).toList(),
                node.type() == Type.SCRIPT ? toScript(node, graph, inputs, canEdit) : null,
                toPerson(node.getSubmittedBy()),
                node.getSubmittedAt(),
                toPerson(node.getReviewedBy()),
                node.getReviewedAt(),
                node.getReviewComment()
        );
    }

    private static ProjectPerson toPerson(User user) {
        return user == null ? null : ProjectPerson.from(user);
    }

    private boolean canChangeStatus(
            Project project, List<ProjectMember> members, RoadmapNode node, SecurityUser user
    ) {
        boolean assigned = assignees.findByProject(project.getId()).stream()
                .anyMatch(assignee -> assignee.getNode().getId().equals(node.getId()) && isSelf(assignee, user));
        return canChangeStatus(node, policy.canEdit(project, members, user), assigned);
    }

    private static boolean canChangeStatus(RoadmapNode node, boolean canEdit, boolean assigned) {
        return (node.type() == Type.TASK || node.type() == Type.EVENT) && (canEdit || assigned);
    }

    private void assign(
            RoadmapNode node, List<Long> userIds, List<RoadmapAssignee> assigned,
            Project project, List<ProjectMember> members, SecurityUser user
    ) {
        Map<Long, User> participants = new HashMap<>();
        members.forEach(member -> participants.put(member.getUser().getId(), member.getUser()));
        if (project.getOwner() != null) {
            participants.put(project.getOwner().getId(), project.getOwner());
        }
        // 編集している間に、参加から外れた人がいる
        if (!participants.keySet().containsAll(userIds)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }

        assignees.deleteAll(assigned.stream()
                .filter(assignee -> !userIds.contains(assignee.getUser().getId()))
                .toList());
        List<Long> currentIds = assigned.stream().map(assignee -> assignee.getUser().getId()).toList();
        List<User> added = userIds.stream().filter(id -> !currentIds.contains(id)).map(participants::get).toList();
        assignees.saveAll(added.stream().map(person -> new RoadmapAssignee(node, person)).toList());
        notifier.assigned(node, added, user.getUser());
    }

    private static void apply(RoadmapNodeRequest request, RoadmapNode node) {
        String description = request.description();

        node.setTitle(request.title().strip());
        node.setDescription(description == null || description.isBlank() ? null : description.strip());
        node.setDueDate(request.dueDate());
        node.setRequiredTags(request.fileType().tags());
        node.setAllowedExtensions(request.fileType().extensions());
        node.setScript(request.script() == null ? null : request.script().name());
    }

    private Project findForUpdate(Long projectId) {
        return projects.findForUpdate(projectId).orElseThrow(RoadmapService::notFound);
    }

    /** 権限はプロジェクトごとに判定するため、別のプロジェクトの項目を指定できないようにする */
    private RoadmapNode findNode(Long projectId, Long nodeId) {
        return nodes.findById(nodeId)
                .filter(node -> node.getProject().getId().equals(projectId))
                .orElseThrow(RoadmapService::notFound);
    }

    private List<ProjectMember> requireEditor(Project project, SecurityUser user) {
        List<ProjectMember> current = members.findByProject(project.getId());
        require(policy.canEdit(project, current, user));
        return current;
    }

    private static boolean isSelf(RoadmapAssignee assignee, SecurityUser user) {
        return assignee.getUser().getId().equals(user.getUser().getId());
    }

    private static void require(boolean allowed) {
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    private static void requireValid(boolean valid) {
        if (!valid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
    }

    /** 画面を開いた後に、ほかの人の操作やファイルの変更で、できなくなっていた */
    private static void requireState(boolean current) {
        if (!current) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
