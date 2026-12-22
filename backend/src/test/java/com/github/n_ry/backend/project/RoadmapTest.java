package com.github.n_ry.backend.project;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.CustomUserDetailsService;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.config.SecurityConfig;
import com.github.n_ry.backend.notification.model.NotificationType;
import com.github.n_ry.backend.notification.service.NotificationEvent;
import com.github.n_ry.backend.notification.service.TargetHandledEvent;
import com.github.n_ry.backend.project.controller.RoadmapController;
import com.github.n_ry.backend.project.model.Project;
import com.github.n_ry.backend.project.model.ProjectMember;
import com.github.n_ry.backend.project.model.RoadmapAssignee;
import com.github.n_ry.backend.project.model.RoadmapDeliverable;
import com.github.n_ry.backend.project.model.RoadmapEdge;
import com.github.n_ry.backend.project.model.RoadmapFileType;
import com.github.n_ry.backend.project.model.RoadmapNode;
import com.github.n_ry.backend.project.model.RoadmapNode.Status;
import com.github.n_ry.backend.project.model.RoadmapNode.Type;
import com.github.n_ry.backend.project.model.RoadmapScriptInput;
import com.github.n_ry.backend.project.repository.ProjectMemberRepository;
import com.github.n_ry.backend.project.repository.ProjectRepository;
import com.github.n_ry.backend.project.repository.RoadmapAssigneeRepository;
import com.github.n_ry.backend.project.repository.RoadmapDeliverableRepository;
import com.github.n_ry.backend.project.repository.RoadmapEdgeRepository;
import com.github.n_ry.backend.project.repository.RoadmapNodeRepository;
import com.github.n_ry.backend.project.repository.RoadmapScriptInputRepository;
import com.github.n_ry.backend.project.service.ProjectAccessPolicy;
import com.github.n_ry.backend.project.service.RoadmapDeliverables;
import com.github.n_ry.backend.project.service.RoadmapNotifier;
import com.github.n_ry.backend.project.service.RoadmapScript;
import com.github.n_ry.backend.project.service.RoadmapScriptInputs;
import com.github.n_ry.backend.project.service.RoadmapScriptRunner;
import com.github.n_ry.backend.project.service.RoadmapService;
import com.github.n_ry.backend.storage.model.FileMetadata;
import com.github.n_ry.backend.storage.repository.FileMetadataRepository;
import com.github.n_ry.backend.storage.service.StorageService;
import com.github.n_ry.backend.user.model.Role;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RoadmapController.class)
@Import({
        SecurityConfig.class, RoleChecker.class, CustomUserDetailsService.class,
        RoadmapService.class, RoadmapScriptInputs.class, RoadmapDeliverables.class, RoadmapNotifier.class, RoadmapScriptRunner.class,
        ProjectAccessPolicy.class
})
@RecordApplicationEvents
class RoadmapTest {
    private static final String URL = "/api/projects/10/roadmap";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ApplicationEvents events;
    @Autowired
    private RoadmapNotifier notifier;
    @MockitoBean
    private UserRepository users;
    @MockitoBean
    private ProjectRepository projects;
    @MockitoBean
    private ProjectMemberRepository members;
    @MockitoBean
    private RoadmapNodeRepository nodeRepository;
    @MockitoBean
    private RoadmapEdgeRepository edgeRepository;
    @MockitoBean
    private RoadmapScriptInputRepository inputRepository;
    @MockitoBean
    private RoadmapAssigneeRepository assigneeRepository;
    @MockitoBean
    private RoadmapDeliverableRepository deliverableRepository;
    @MockitoBean
    private FileMetadataRepository fileRepository;

    @MockitoBean
    private StorageService storage;

    private final List<RoadmapNode> nodes = new ArrayList<>();
    private final List<RoadmapEdge> edges = new ArrayList<>();
    private final List<RoadmapScriptInput> inputs = new ArrayList<>();
    private final List<RoadmapAssignee> assignees = new ArrayList<>();
    private final List<RoadmapDeliverable> deliverables = new ArrayList<>();
    private final List<FileMetadata> files = new ArrayList<>();
    private String output; // スクリプトが最後に出力した内容
    private long nextId = 1;
    private Project project;
    private User owner;
    private User manager;
    private User member;
    private User outsider;
    private User admin;

    @BeforeEach
    void setUp() {
        owner = createUser(1L, "GUEST");
        manager = createUser(2L, "GUEST");
        member = createUser(3L, "GUEST");
        outsider = createUser(4L, "MODERATOR");
        admin = createUser(5L, "ADMIN");
        project = new Project("castle", owner);
        project.setId(10L);

        when(projects.findById(10L)).thenReturn(Optional.of(project));
        when(projects.findForUpdate(10L)).thenReturn(Optional.of(project));
        when(members.findByProject(10L)).thenReturn(List.of(
                new ProjectMember(project, manager, ProjectMember.Role.MANAGER),
                new ProjectMember(project, member, ProjectMember.Role.MEMBER)));
        store(nodeRepository, nodes);
        store(edgeRepository, edges);
        store(inputRepository, inputs);
        when(inputRepository.findByProject(10L)).thenAnswer(invocation -> List.copyOf(inputs));
        store(assigneeRepository, assignees);
        store(deliverableRepository, deliverables);
        when(deliverableRepository.findByProject(10L)).thenAnswer(invocation -> List.copyOf(deliverables));
        when(fileRepository.findAllById(anyIterable())).thenAnswer(invocation -> List.copyOf(files));
        when(fileRepository.findById(any())).thenAnswer(invocation -> files.stream()
                .filter(file -> file.getId().equals(invocation.getArgument(0))).findFirst());
        when(nodeRepository.findByProject(10L)).thenAnswer(invocation -> List.copyOf(nodes));
        when(edgeRepository.findByProject(10L)).thenAnswer(invocation -> List.copyOf(edges));
        when(assigneeRepository.findByProject(10L)).thenAnswer(invocation -> List.copyOf(assignees));
        when(nodeRepository.findById(any())).thenAnswer(invocation -> nodes.stream()
                .filter(node -> node.getId().equals(invocation.getArgument(0))).findFirst());
    }

    // ===== 権限 =====

    @Test
    void loginIsRequired() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isForbidden());
        mvc.perform(post(URL + "/nodes").contentType(MediaType.APPLICATION_JSON).content(node("a")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(projects, nodeRepository);
    }

    @Test
    void everyoneSeesButOnlyEditorsChange() throws Exception {
        long first = addNode(Type.TASK);
        long second = addNode(Type.TASK);
        addEdge(first, second);
        String edgeBody = "{\"sourceId\": %d, \"targetId\": %d}".formatted(first, second);
        String positions = "[{\"id\": %d, \"x\": 5, \"y\": 6}]".formatted(first);

        perform(get(URL), outsider).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes.length()").value(2))
                .andExpect(jsonPath("$.canEdit").value(false));

        for (User denied : List.of(member, outsider)) {
            perform(post(URL + "/nodes").content(node("a")), denied).andExpect(status().isForbidden());
            perform(put(URL + "/nodes/" + first).content(node("a")), denied).andExpect(status().isForbidden());
            perform(delete(URL + "/nodes/" + first), denied).andExpect(status().isForbidden());
            perform(put(URL + "/positions").content(positions), denied).andExpect(status().isForbidden());
            perform(post(URL + "/edges").content(edgeBody), denied).andExpect(status().isForbidden());
            perform(delete(URL + "/edges/" + edges.getFirst().getId()), denied).andExpect(status().isForbidden());
        }
        assertEquals(2, nodes.size());
        assertEquals(1, edges.size());
        assertEquals(0, nodes.getFirst().getX());

        for (User allowed : List.of(owner, manager, admin)) {
            perform(post(URL + "/nodes").content(node("a")), allowed).andExpect(status().isCreated())
                    .andExpect(jsonPath("$.canEdit").value(true));
            perform(put(URL + "/positions").content(positions), allowed).andExpect(status().isNoContent());
        }
        assertEquals(5, nodes.size());
        assertEquals(6, nodes.getFirst().getY());
    }

    @Test
    void nodesOfOtherProjectsAreNotReachable() throws Exception {
        Project other = new Project("other", outsider);
        other.setId(11L);
        long own = addNode(Type.TASK);
        long foreign = nodeRepository.save(new RoadmapNode(other, Type.TASK)).getId();

        perform(put(URL + "/nodes/" + foreign).content(node("a")), owner).andExpect(status().isNotFound());
        perform(delete(URL + "/nodes/" + foreign), owner).andExpect(status().isNotFound());
        perform(put(URL + "/nodes/" + foreign + "/status").content("{\"status\": \"IN_PROGRESS\"}"), owner)
                .andExpect(status().isNotFound());
        connect(own, foreign).andExpect(status().isNotFound());
    }

    // ===== 項目 =====

    @Test
    void invalidNodesAreRejected() throws Exception {
        for (String invalid : List.of(
                node(" "),
                node("a".repeat(101)),
                "{\"title\": \"a\", \"position\": {\"x\": 0, \"y\": 0}}",
                "{\"type\": \"TASK\", \"title\": \"a\"}",
                "{\"type\": \"TASK\", \"title\": \"a\", \"position\": {\"x\": 1e999, \"y\": 0}}",
                "{\"type\": \"SCRIPT\", \"title\": \"a\", \"position\": {\"x\": 0, \"y\": 0}}",
                "{\"type\": \"SCRIPT\", \"title\": \"a\", \"script\": \"rm -rf\", \"position\": {\"x\": 0, \"y\": 0}}",
                "{\"type\": \"TASK\", \"title\": \"a\", \"script\": \"FILE_LIST\", \"position\": {\"x\": 0, \"y\": 0}}",
                "{\"type\": \"EVENT\", \"title\": \"a\", \"assigneeIds\": [3], \"position\": {\"x\": 0, \"y\": 0}}"
        )) {
            perform(post(URL + "/nodes").content(invalid), owner).andExpect(status().isBadRequest());
        }
        assertTrue(nodes.isEmpty());
    }

    @Test
    void onlyParticipantsAreAssigned() throws Exception {
        long id = addNode(Type.TASK);

        update(id, "a", "[1, 3, 3]", 0).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[0].assignees[*].id").value(contains(1, 3)))
                .andExpect(jsonPath("$.nodes[0].assignees[0].email").doesNotExist());
        update(id, "a", "[2, 3]", 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[0].assignees[*].id").value(contains(3, 2)));
        update(id, "a", "[4]", 2).andExpect(status().isConflict());
        assertEquals(2, assignees.size());
    }

    @Test
    void editBasedOnOldContentIsRejectedButMovingDoesNotInterfere() throws Exception {
        long id = addNode(Type.TASK);
        perform(put(URL + "/positions").content("[{\"id\": %d, \"x\": 1, \"y\": 1}, {\"id\": 99, \"x\": 1, \"y\": 1}]"
                .formatted(id)), manager).andExpect(status().isNoContent());

        update(id, "first", "[]", 0).andExpect(status().isOk());
        update(id, "second", "[]", 0).andExpect(status().isConflict());
        assertEquals("first", nodes.getFirst().getTitle());
    }

    @Test
    void deletingNodeRemovesEverythingOnIt() throws Exception {
        long first = addNode(Type.TASK);
        long second = addNode(Type.TASK);
        long third = addNode(Type.TASK);
        addEdge(first, second);
        addEdge(second, third);
        addEdge(first, third);
        assigneeRepository.save(new RoadmapAssignee(nodes.get(1), member));
        deliverableRepository.save(new RoadmapDeliverable(nodes.get(1), addFile(100L, true)));

        perform(delete(URL + "/nodes/" + second), owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes.length()").value(2))
                .andExpect(jsonPath("$.edges.length()").value(1));
        assertTrue(assignees.isEmpty());
        assertTrue(deliverables.isEmpty());
    }

    // ===== 状態 =====

    @Test
    void assigneesAndEditorsStartTasks() throws Exception {
        long id = addNode(Type.TASK);
        changeStatus(id, Status.IN_PROGRESS, member).andExpect(status().isForbidden());

        assigneeRepository.save(new RoadmapAssignee(nodes.getFirst(), member));
        perform(get(URL), member).andExpect(jsonPath("$.nodes[0].canChangeStatus").value(true));
        changeStatus(id, Status.IN_PROGRESS, member).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[0].status").value("IN_PROGRESS"));
        changeStatus(id, Status.TODO, manager).andExpect(status().isOk());
    }

    @Test
    void tasksAreNotCompletedWithoutApproval() throws Exception {
        long id = addNode(Type.TASK);

        changeStatus(id, Status.DONE, owner).andExpect(status().isBadRequest());
        nodes.getFirst().changeStatus(Status.DONE);
        changeStatus(id, Status.TODO, owner).andExpect(status().isConflict());
    }

    @Test
    void milestoneIsReachedWhenEverythingBeforeItIsDone() throws Exception {
        long first = addNode(Type.EVENT);
        long second = addNode(Type.EVENT);
        long milestone = addNode(Type.MILESTONE);
        long next = addNode(Type.MILESTONE);
        long task = addNode(Type.TASK);
        addEdge(first, milestone);
        addEdge(second, milestone);
        addEdge(milestone, next);
        addEdge(next, task);

        changeStatus(milestone, Status.DONE, owner).andExpect(status().isForbidden());
        changeStatus(first, Status.DONE, owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[2].status").value("TODO"))
                .andExpect(jsonPath("$.nodes[4].waiting").value(true));
        changeStatus(second, Status.DONE, owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[2].status").value("DONE"))
                .andExpect(jsonPath("$.nodes[3].status").value("DONE"))
                .andExpect(jsonPath("$.nodes[4].waiting").value(false));
        changeStatus(second, Status.TODO, owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[3].status").value("TODO"));
    }

    @Test
    void milestoneWithNothingBeforeItIsNotReached() throws Exception {
        addNode(Type.MILESTONE);

        perform(get(URL), owner)
                .andExpect(jsonPath("$.nodes[0].status").value("TODO"))
                .andExpect(jsonPath("$.nodes[0].waiting").value(false));
    }

    // ===== 成果物と承認 =====

    @Test
    void taskIsDoneAfterApprovalAndReachesMilestone() throws Exception {
        long id = addWork();
        addEdge(id, addNode(Type.MILESTONE));
        addFile(100L, true);

        act(id, "submit", "", member).andExpect(status().isConflict()); // 成果物が無い
        attach(id, 100, member).andExpect(status().isOk());
        attach(id, 100, member).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[0].deliverables.length()").value(1));
        act(id, "submit", "", member).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[0].status").value("IN_REVIEW"))
                .andExpect(jsonPath("$.nodes[0].submittedBy.id").value(3));
        review(id, true, null, manager).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[0].status").value("DONE"))
                .andExpect(jsonPath("$.nodes[0].reviewedBy.id").value(2))
                .andExpect(jsonPath("$.nodes[1].status").value("DONE"));

        act(id, "reopen", "", member).andExpect(status().isForbidden());
        act(id, "reopen", "", owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[0].status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.nodes[0].submittedBy").isEmpty())
                .andExpect(jsonPath("$.nodes[1].status").value("TODO"));
    }

    @Test
    void onlyAssigneesSubmitAndOnlyEditorsReview() throws Exception {
        long id = addWork();
        addFile(100L, true);
        attach(id, 100, outsider).andExpect(status().isForbidden());
        attach(id, 100, member).andExpect(status().isOk());
        String deliverable = URL + "/nodes/" + id + "/deliverables/" + deliverables.getFirst().getId();
        perform(delete(deliverable), outsider).andExpect(status().isForbidden());
        act(id, "submit", "", outsider).andExpect(status().isForbidden());
        act(id, "submit", "", member).andExpect(status().isOk());

        act(id, "withdraw", "", outsider).andExpect(status().isForbidden());
        for (User denied : List.of(member, outsider)) {
            review(id, true, null, denied).andExpect(status().isForbidden());
            review(id, false, "fix", denied).andExpect(status().isForbidden());
        }
        assertEquals(Status.IN_REVIEW, nodes.getFirst().status());
        assertEquals(1, deliverables.size());
    }

    @Test
    void submittedTaskIsLockedUntilWithdrawn() throws Exception {
        long id = addWork();
        addFile(100L, true);
        addFile(101L, true);
        attach(id, 100, member);
        act(id, "submit", "", member).andExpect(status().isOk());
        String deliverable = URL + "/nodes/" + id + "/deliverables/" + deliverables.getFirst().getId();

        attach(id, 101, member).andExpect(status().isConflict());
        perform(delete(deliverable), member).andExpect(status().isConflict());
        changeStatus(id, Status.TODO, owner).andExpect(status().isConflict());
        act(id, "submit", "", member).andExpect(status().isConflict());

        act(id, "withdraw", "", member).andExpect(status().isOk());
        review(id, true, null, owner).andExpect(status().isConflict());
        perform(delete(deliverable), member).andExpect(status().isOk());
        assertTrue(deliverables.isEmpty());
    }

    @Test
    void returningNeedsCommentThatStaysUntilApproval() throws Exception {
        long id = addWork();
        addFile(100L, true);
        attach(id, 100, member);
        act(id, "submit", "", member);

        review(id, false, " ", owner).andExpect(status().isBadRequest());
        review(id, false, "a".repeat(2001), owner).andExpect(status().isBadRequest());
        review(id, false, "fix the wall", owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[0].status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.nodes[0].reviewComment").value("fix the wall"));
        act(id, "submit", "", member).andExpect(jsonPath("$.nodes[0].reviewComment").value("fix the wall"));
        review(id, true, null, owner).andExpect(jsonPath("$.nodes[0].reviewComment").isEmpty());
    }

    @Test
    void reviewOfOlderSubmissionIsRejected() throws Exception {
        long id = addWork();
        addFile(100L, true);
        attach(id, 100, member);
        act(id, "submit", "", member);

        act(id, "review", "{\"approved\": true, \"submittedAt\": \"2020-01-01T00:00:00Z\"}", owner)
                .andExpect(status().isConflict());
        act(id, "review", "{\"approved\": true}", owner).andExpect(status().isBadRequest());
        assertEquals(Status.IN_REVIEW, nodes.getFirst().status());
    }

    @Test
    void privateOrDeletedFilesBlockSubmissionAndApproval() throws Exception {
        long id = addWork();
        FileMetadata file = addFile(100L, false);
        attach(id, 100, member).andExpect(status().isOk());
        act(id, "submit", "", member).andExpect(status().isConflict());

        file.setIsPublic(true);
        act(id, "submit", "", member).andExpect(status().isOk());
        file.setIsPublic(false);
        review(id, true, null, owner).andExpect(status().isConflict());
        files.clear();
        review(id, true, null, owner).andExpect(status().isConflict());
        review(id, false, "deleted", owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[0].deliverables[0].state").value("DELETED"))
                .andExpect(jsonPath("$.nodes[0].deliverables[0].name").value("file100"));
    }

    @Test
    void requiredTagsAreNormalizedAndOnlyForTasks() throws Exception {
        long id = addNode(Type.TASK);
        requireTags(id, "[\" Model \", \"model\", \"\", null, \"塔\"]", 0).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[0].requiredTags").value(contains("model", "塔")));
        requireTags(id, "[\"a,b\"]", 1).andExpect(status().isBadRequest());
        requireTags(id, "[\"%s\"]".formatted("a".repeat(51)), 1).andExpect(status().isBadRequest());
        requireTags(id, "[1,2,3,4,5,6,7,8,9,10,11]", 1).andExpect(status().isBadRequest());

        requireTags(addNode(Type.EVENT), "[\"model\"]", 0).andExpect(status().isBadRequest());
        perform(get(URL), owner).andExpect(jsonPath("$.nodes[1].requiredTags.length()").value(0));
    }

    @Test
    void everyDeliverableNeedsRequiredTags() throws Exception {
        long id = addWork();
        nodes.getFirst().setRequiredTags(List.of("model", "texture"));
        FileMetadata first = addFile(100L, true);
        first.setTags(List.of("Model", "texture", "extra"));
        FileMetadata second = addFile(101L, true); // タグは null
        attach(id, 100, member);
        attach(id, 101, member).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[0].deliverables[0].missingTags.length()").value(0))
                .andExpect(jsonPath("$.nodes[0].deliverables[1].missingTags").value(contains("model", "texture")));
        act(id, "submit", "", member).andExpect(status().isConflict());

        second.setTags(List.of("model", "texture"));
        act(id, "submit", "", member).andExpect(status().isOk());
        second.setTags(List.of("model"));
        review(id, true, null, owner).andExpect(status().isConflict());
        second.setTags(List.of("model", "texture"));
        review(id, true, null, owner).andExpect(status().isOk());
    }

    @Test
    void tagsOfPrivateFilesAreHidden() throws Exception {
        long id = addWork();
        nodes.getFirst().setRequiredTags(List.of("model"));
        addFile(100L, false);
        attach(id, 100, member).andExpect(jsonPath("$.nodes[0].deliverables[0].missingTags[0]").value("model"));
        perform(get(URL), outsider).andExpect(jsonPath("$.nodes[0].deliverables[0].missingTags.length()").value(0));
    }

    @Test
    void namesOfPrivateFilesAreHidden() throws Exception {
        long id = addWork();
        addFile(100L, false);
        attach(id, 100, manager).andExpect(status().isNotFound()); // 閲覧できないファイルは追加もできない
        attach(id, 100, member).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[0].deliverables[0].name").value("file100"));

        perform(get(URL), outsider)
                .andExpect(jsonPath("$.nodes[0].deliverables[0].state").value("PRIVATE"))
                .andExpect(jsonPath("$.nodes[0].deliverables[0].fileId").isEmpty())
                .andExpect(jsonPath("$.nodes[0].deliverables[0].name").isEmpty());
        files.clear();
        perform(get(URL), outsider)
                .andExpect(jsonPath("$.nodes[0].deliverables[0].state").value("DELETED"))
                .andExpect(jsonPath("$.nodes[0].deliverables[0].name").isEmpty());
    }

    @Test
    void onlyTasksHaveDeliverables() throws Exception {
        long event = addNode(Type.EVENT);
        addFile(100L, true);

        attach(event, 100, owner).andExpect(status().isBadRequest());
        act(event, "submit", "", owner).andExpect(status().isBadRequest());
        changeStatus(event, Status.IN_REVIEW, owner).andExpect(status().isBadRequest());
        changeStatus(event, Status.DONE, owner).andExpect(status().isOk());
        act(event, "reopen", "", owner).andExpect(status().isConflict());
        changeStatus(addNode(Type.TASK), Status.IN_REVIEW, owner).andExpect(status().isBadRequest());
    }

    // ===== 通知 =====

    @Test
    void reviewersAreToldAboutSubmissionAndParticipantsAboutResult() throws Exception {
        long id = addWork();
        addFile(100L, true);
        attach(id, 100, member);
        act(id, "submit", "", member);
        assertEquals(List.of(1L, 2L), recipients(NotificationType.TASK_SUBMITTED));

        // 申請した後に担当から外れた人にも、結果を届ける
        assignees.clear();
        assigneeRepository.save(new RoadmapAssignee(nodes.getFirst(), manager));
        review(id, false, "fix", owner).andExpect(status().isOk());
        assertEquals(List.of(3L, 2L), recipients(NotificationType.TASK_RETURNED));
        assertEquals("fix", events.stream(NotificationEvent.class)
                .filter(event -> event.type() == NotificationType.TASK_RETURNED).findFirst().orElseThrow().detail());

        act(id, "submit", "", manager).andExpect(status().isOk());
        review(id, true, null, owner).andExpect(status().isOk());
        assertEquals(List.of(2L), recipients(NotificationType.TASK_APPROVED));
        assertTrue(events.stream(NotificationEvent.class)
                .allMatch(event -> event.projectId() == 10L && event.targetId() == id));
    }

    @Test
    void onlyNewAssigneesAreTold() throws Exception {
        perform(post(URL + "/nodes").content(
                "{\"type\": \"TASK\", \"title\": \"a\", \"assigneeIds\": [3], \"position\": {\"x\": 0, \"y\": 0}}"), owner)
                .andExpect(status().isCreated());
        long id = nodes.getFirst().getId();
        assertEquals(List.of(3L), recipients(NotificationType.TASK_ASSIGNED));

        update(id, "wall", "[2, 3]", 0).andExpect(status().isOk());
        update(id, "wall", "[3]", 1).andExpect(status().isOk());
        update(id, "wall", "[3, 4]", 2).andExpect(status().isConflict()); // 参加していない
        assertEquals(List.of(3L, 2L), recipients(NotificationType.TASK_ASSIGNED));

        NotificationEvent last = events.stream(NotificationEvent.class).reduce((a, b) -> b).orElseThrow();
        assertEquals("wall", last.title());
        assertEquals(id, last.targetId());
        assertEquals(10L, last.projectId());
        assertEquals(1L, last.actorId()); // 自分を担当にしたときは、送る側で除く
    }

    @Test
    void rejectedOperationsAreNotNotified() throws Exception {
        long id = addWork();
        act(id, "submit", "", member).andExpect(status().isConflict());
        review(id, true, null, owner).andExpect(status().isConflict());

        assertEquals(0, events.stream(NotificationEvent.class).count());
        assertEquals(0, events.stream(TargetHandledEvent.class).count());
    }

    @Test
    void withdrawingOrDeletingClearsReviewRequests() throws Exception {
        long id = addWork();
        addFile(100L, true);
        attach(id, 100, member);
        act(id, "submit", "", member);
        act(id, "withdraw", "", member).andExpect(status().isOk());
        assertEquals(2, events.stream(TargetHandledEvent.class).count());

        perform(delete(URL + "/nodes/" + id), owner).andExpect(status().isOk());
        assertEquals(3, events.stream(TargetHandledEvent.class).filter(event -> event.targetId() == id).count());
    }

    @Test
    void assigneesAreRemindedTheDayBefore() {
        addWork();
        LocalDate tomorrow = LocalDate.now(ZoneId.of("Asia/Tokyo")).plusDays(1);
        when(assigneeRepository.findUnsubmittedDueOn(tomorrow)).thenReturn(List.copyOf(assignees));

        notifier.remindDueTomorrow();
        assertEquals(List.of(3L), recipients(NotificationType.TASK_DUE_SOON));
    }

    private List<Long> recipients(NotificationType type) {
        return events.stream(NotificationEvent.class)
                .filter(event -> event.type() == type)
                .map(NotificationEvent::recipientId)
                .toList();
    }

    // ===== スクリプト =====

    @Test
    void scriptOutputsFileFromPublicDeliverables() throws Exception {
        long task = addDoneTask(addFile(100L, true), addFile(101L, false));
        long script = addScript();
        addEdge(task, script);
        addEdge(script, addNode(Type.MILESTONE));
        perform(get(URL), owner)
                .andExpect(jsonPath("$.nodes[1].script.canRun").value(true))
                .andExpect(jsonPath("$.nodes[1].inputs[0].fileIds").value(contains(100)));

        act(script, "run", "", manager).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[1].status").value("DONE"))
                .andExpect(jsonPath("$.nodes[1].script.ranBy.id").value(2))
                .andExpect(jsonPath("$.nodes[1].script.stale").value(false))
                .andExpect(jsonPath("$.nodes[1].deliverables[0].name").value("a_b.txt"))
                .andExpect(jsonPath("$.nodes[2].status").value("DONE"));
        assertEquals("input\tfile\tversion\tuploader\ttags\nfiles\tfile100\t\tUser 3\t\n", output);
        assertEquals(1000, files.getLast().getVersion());
        Long firstOutput = files.getLast().getId();

        // 入力が変わったことを知らせ、出力し直すと置き換わる
        files.get(1).setIsPublic(true);
        perform(get(URL), owner).andExpect(jsonPath("$.nodes[1].script.stale").value(true));
        act(script, "run", "", owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[1].script.stale").value(false))
                .andExpect(jsonPath("$.nodes[1].deliverables.length()").value(1));
        assertEquals(1001, files.getLast().getVersion());
        // 出力し直したファイルは、前の出力の次の版になる
        assertEquals(firstOutput, files.getLast().getSeriesId());
    }

    @Test
    void onlyEditorsRunScripts() throws Exception {
        long task = addDoneTask(addFile(100L, true));
        long script = addScript();
        addEdge(task, script);

        mvc.perform(post(URL + "/nodes/" + script + "/run")).andExpect(status().isForbidden());
        for (User denied : List.of(member, outsider)) {
            act(script, "run", "", denied).andExpect(status().isForbidden());
            perform(get(URL), denied).andExpect(jsonPath("$.nodes[1].script.canRun").value(false));
        }
        act(task, "run", "", owner).andExpect(status().isBadRequest());
        changeStatus(script, Status.DONE, owner).andExpect(status().isForbidden());
        attach(script, 100, owner).andExpect(status().isForbidden());
        verifyNoInteractions(storage);
        for (User allowed : List.of(owner, manager, admin)) {
            act(script, "run", "", allowed).andExpect(status().isOk());
        }
    }

    @Test
    void scriptNeedsFinishedPredecessorsAndInputs() throws Exception {
        long script = addScript();
        act(script, "run", "", owner).andExpect(status().isConflict());

        long task = addDoneTask(addFile(100L, true));
        addEdge(task, script);
        nodes.getLast().changeStatus(Status.IN_PROGRESS);
        act(script, "run", "", owner).andExpect(status().isConflict());

        nodes.getLast().changeStatus(Status.DONE);
        files.getFirst().setIsPublic(false);
        act(script, "run", "", owner).andExpect(status().isConflict());
        verifyNoInteractions(storage);
    }

    @Test
    void failedScriptCanRunAgain() throws Exception {
        long task = addDoneTask(addFile(100L, true));
        long script = addScript();
        addEdge(task, script);
        doThrow(new IOException("down")).when(storage).saveGenerated(any(), any(), any(), anyInt(), any(), any(), any());

        act(script, "run", "", owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[1].status").value("TODO"))
                .andExpect(jsonPath("$.nodes[1].script.failed").value(true))
                .andExpect(jsonPath("$.nodes[1].script.canRun").value(true));
    }

    @Test
    void runningScriptIsNotStartedTwiceUntilTimeout() throws Exception {
        long task = addDoneTask(addFile(100L, true));
        long script = addScript();
        addEdge(task, script);
        nodes.getLast().startRun(owner, List.of(100L));
        act(script, "run", "", owner).andExpect(status().isConflict());

        nodes.getLast().setRanAt(Instant.now().minus(Duration.ofMinutes(11)));
        act(script, "run", "", owner).andExpect(status().isOk());
    }

    @Test
    void onlyItemsWhoseFilesAlwaysMatchConnectToInput() throws Exception {
        long script = addScript();
        long input = addInput(script, "models", List.of("model"), List.of("glb", "gltf"), null);

        connect(addTask(List.of("model", "extra"), List.of("glb")), script, input).andExpect(status().isOk())
                .andExpect(jsonPath("$.edges[0].inputId").value(input));
        connect(addTask(List.of(), List.of("glb")), script, input).andExpect(status().isConflict());
        connect(addTask(List.of("model"), List.of()), script, input).andExpect(status().isConflict());
        connect(addTask(List.of("model"), List.of("glb", "png")), script, input).andExpect(status().isConflict());
        connect(addNode(Type.EVENT), script, input).andExpect(status().isConflict());
        connect(addNode(Type.MILESTONE), script, input).andExpect(status().isConflict());
        assertEquals(1, edges.size());
    }

    @Test
    void scriptsConnectByOutputExtension() throws Exception {
        long source = addScript();
        long target = addScript();
        long text = addInput(target, "text", List.of(), List.of("txt"), null);
        long image = addInput(target, "image", List.of(), List.of("png"), null);

        connect(source, target, image).andExpect(status().isConflict());
        connect(source, target, text).andExpect(status().isOk());
    }

    @Test
    void connectionNeedsInputOfThatScript() throws Exception {
        long script = addScript();
        long otherScript = addScript();
        long task = addNode(Type.TASK);
        long otherInput = inputs.getLast().getId();

        connect(task, script).andExpect(status().isBadRequest());
        connect(script, task, otherInput).andExpect(status().isBadRequest());
        connect(task, script, otherInput).andExpect(status().isNotFound());
        connect(task, otherScript, otherInput).andExpect(status().isOk());
    }

    @Test
    void fixedInputTakesNoMoreItemsThanFilesAndConnectingAgainMoves() throws Exception {
        long script = addScript();
        long any = inputs.getFirst().getId();
        long fixed = addInput(script, "one", List.of(), List.of(), 1);
        long first = addNode(Type.TASK);
        long second = addNode(Type.TASK);

        connect(first, script, fixed).andExpect(status().isOk());
        connect(first, script, fixed).andExpect(status().isOk());
        connect(second, script, fixed).andExpect(status().isConflict());
        connect(first, script, any).andExpect(status().isOk())
                .andExpect(jsonPath("$.edges.length()").value(1))
                .andExpect(jsonPath("$.edges[0].inputId").value(any));
        connect(second, script, fixed).andExpect(status().isOk());
    }

    @Test
    void scriptRunsOnlyWithFixedNumberOfFiles() throws Exception {
        long script = addScript();
        inputs.clear();
        addInput(script, "pair", List.of(), List.of(), 2);
        addEdge(addDoneTask(addFile(100L, true)), script);
        act(script, "run", "", owner).andExpect(status().isConflict());

        deliverableRepository.save(new RoadmapDeliverable(nodes.getLast(), addFile(101L, true)));
        act(script, "run", "", owner).andExpect(status().isOk());

        deliverableRepository.save(new RoadmapDeliverable(nodes.getLast(), addFile(102L, true)));
        act(script, "run", "", owner).andExpect(status().isConflict());
    }

    @Test
    void filesThatNoLongerMatchAreNotUsed() throws Exception {
        long script = addScript();
        long task = addDoneTask(addFile(100L, true), addFile(101L, true));
        nodes.getLast().setAllowedExtensions(List.of("png"));
        files.getFirst().setName("a.PNG");
        addEdge(task, script);

        perform(get(URL), owner)
                .andExpect(jsonPath("$.nodes[0].inputs[0].fileIds").value(contains(100)));
    }

    @Test
    void inputsAreSavedWithScriptAndUnsuitableLinesAreRemoved() throws Exception {
        perform(post(URL + "/nodes").content(script("null", "Model", "[\" .GLB \", \"glb\"]", "2")), owner)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nodes[0].inputs[0].extensions").value(contains("glb")))
                .andExpect(jsonPath("$.nodes[0].inputs[0].count").value(2));
        long script = nodes.getFirst().getId();
        long input = inputs.getFirst().getId();
        long task = addTask(List.of(), List.of("glb"));
        connect(task, script, input).andExpect(status().isOk());

        String path = URL + "/nodes/" + script;
        perform(put(path).content(script(input + "", "Renamed", "[\"glb\"]", "null")), owner)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.edges.length()").value(1))
                .andExpect(jsonPath("$.nodes[0].inputs[0].name").value("Renamed"));
        nodes.getFirst().setVersion(0);
        perform(put(path).content(script("999", "a", "[]", "null")), owner).andExpect(status().isConflict());

        nodes.getFirst().setVersion(0);
        perform(put(path).content(script("null", "New", "[\"png\"]", "null")), owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.edges.length()").value(0))
                .andExpect(jsonPath("$.nodes[0].inputs.length()").value(1));

        perform(delete(path), owner).andExpect(status().isOk());
        assertTrue(inputs.isEmpty());
    }

    @Test
    void changingTaskConditionsRemovesUnsuitableLines() throws Exception {
        long script = addScript();
        long input = addInput(script, "models", List.of("model"), List.of(), null);
        long task = addTask(List.of("model"), List.of());
        connect(task, script, input).andExpect(status().isOk());

        requireTags(task, "[\"model\", \"texture\"]", 0).andExpect(jsonPath("$.edges.length()").value(1));
        requireTags(task, "[\"texture\"]", 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.edges.length()").value(0));
    }

    @Test
    void milestoneWithInputsTakesOnlyMatchingItemsAndNeedsTheirFiles() throws Exception {
        long milestone = addNode(Type.MILESTONE);
        long input = addInput(milestone, "models", List.of(), List.of("glb"), 2);
        long task = addDoneTask(addFile(100L, true));
        nodes.getLast().setAllowedExtensions(List.of("glb"));
        files.getFirst().setName("a.glb");

        connect(addNode(Type.EVENT), milestone, input).andExpect(status().isConflict());
        connect(task, milestone).andExpect(status().isConflict()); // 入力を選んでいない
        connect(task, milestone, input).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[0].inputs[0].fileIds").value(contains(100)))
                .andExpect(jsonPath("$.nodes[0].status").value("TODO"));

        inputs.getFirst().update("models", new RoadmapFileType(List.of(), List.of("glb")), 1);
        perform(get(URL), owner).andExpect(jsonPath("$.nodes[0].status").value("DONE"));
    }

    @Test
    void restrictingMilestoneKeepsMatchingLinesAndLiftingKeepsAll() throws Exception {
        long milestone = addNode(Type.MILESTONE);
        connect(addTask(List.of(), List.of("glb")), milestone).andExpect(status().isOk());
        connect(addTask(List.of(), List.of("png")), milestone).andExpect(status().isOk());
        connect(addTask(List.of(), List.of("glb")), milestone).andExpect(status().isOk());

        String path = URL + "/nodes/" + milestone;
        perform(put(path).content("""
                {"title": "a", "version": 0, "inputs": [{"name": "model", "extensions": ["glb"], "count": 1}]}
                """), manager).andExpect(status().isOk())
                .andExpect(jsonPath("$.edges.length()").value(1))
                .andExpect(jsonPath("$.edges[0].inputId").value(inputs.getFirst().getId()));
        perform(put(path).content("{\"title\": \"a\", \"version\": 1}"), manager).andExpect(status().isOk())
                .andExpect(jsonPath("$.edges.length()").value(1))
                .andExpect(jsonPath("$.edges[0].inputId").isEmpty())
                .andExpect(jsonPath("$.nodes[0].inputs.length()").value(0));
    }

    @Test
    void invalidInputsAreRejected() throws Exception {
        for (String invalid : List.of(
                script("null", " ", "[]", "1"),
                script("null", "a".repeat(51), "[]", "1"),
                script("null", "a", "[]", "0"),
                script("null", "a", "[]", "101"),
                script("null", "a", "[\"p/ng\"]", "1"),
                "{\"type\": \"TASK\", \"title\": \"a\", \"inputs\": [{\"name\": \"a\"}], \"position\": {\"x\": 0, \"y\": 0}}",
                "{\"type\": \"SCRIPT\", \"title\": \"a\", \"script\": \"FILE_LIST\", \"position\": {\"x\": 0, \"y\": 0}}"
        )) {
            perform(post(URL + "/nodes").content(invalid), owner).andExpect(status().isBadRequest());
        }
        assertTrue(nodes.isEmpty());
    }

    @Test
    void deliverablesNeedAllowedExtension() throws Exception {
        long id = addWork();
        nodes.getFirst().setAllowedExtensions(List.of("png"));
        FileMetadata file = addFile(100L, true);
        attach(id, 100, member).andExpect(jsonPath("$.nodes[0].deliverables[0].extensionAllowed").value(false));
        act(id, "submit", "", member).andExpect(status().isConflict());

        file.setName("wall.png");
        act(id, "submit", "", member).andExpect(status().isOk());
    }

    private static String script(String inputId, String name, String extensions, String count) {
        return """
                {"type": "SCRIPT", "title": "a", "script": "FILE_LIST", "position": {"x": 0, "y": 0}, "version": 0,
                 "inputs": [{"id": %s, "name": "%s", "extensions": %s, "count": %s}]}
                """.formatted(inputId, name, extensions, count);
    }

    private long addTask(List<String> tags, List<String> extensions) {
        long id = addNode(Type.TASK);
        nodes.getLast().setRequiredTags(tags);
        nodes.getLast().setAllowedExtensions(extensions);
        return id;
    }

    private long addInput(long scriptId, String name, List<String> tags, List<String> extensions, Integer count) {
        RoadmapScriptInput input = new RoadmapScriptInput(nodeRepository.findById(scriptId).orElseThrow());
        input.update(name, new RoadmapFileType(tags, extensions), count);
        return inputRepository.save(input).getId();
    }

    private ResultActions connect(long sourceId, long targetId, long inputId) throws Exception {
        return perform(post(URL + "/edges").content(
                "{\"sourceId\": %d, \"targetId\": %d, \"inputId\": %d}".formatted(sourceId, targetId, inputId)), owner);
    }

    private long addDoneTask(FileMetadata... outputs) {
        long id = addNode(Type.TASK);
        nodes.getLast().changeStatus(Status.DONE);
        for (FileMetadata file : outputs) {
            deliverableRepository.save(new RoadmapDeliverable(nodes.getLast(), file));
        }
        return id;
    }

    private long addScript() throws IOException {
        long id = addNode(Type.SCRIPT);
        nodes.getLast().setTitle("a/b");
        nodes.getLast().setScript(RoadmapScript.FILE_LIST.name());
        addInput(id, "files", List.of(), List.of(), null);
        doAnswer(invocation -> {
            output = new String(invocation.<byte[]>getArgument(2), StandardCharsets.UTF_8);
            FileMetadata file = addFile(500L + files.size(), true);
            file.setName(invocation.getArgument(0));
            file.setVersion(invocation.getArgument(3));
            Long seriesId = invocation.getArgument(4);
            file.setSeriesId(seriesId != null ? seriesId : file.getId());
            return file;
        }).when(storage).saveGenerated(any(), any(), any(), anyInt(), any(), any(), any());
        clearInvocations(storage);
        return id;
    }

    // ===== プロジェクトの完了 =====

    @Test
    void onlyEditorsChooseCompletionNode() throws Exception {
        long id = addNode(Type.EVENT);
        mvc.perform(put(URL + "/completion").contentType(MediaType.APPLICATION_JSON).content("{\"nodeId\": 1}"))
                .andExpect(status().isForbidden());
        for (User denied : List.of(member, outsider)) {
            setCompletion(id, denied).andExpect(status().isForbidden());
        }
        assertNull(project.getCompletionNodeId());
        for (User allowed : List.of(owner, manager, admin)) {
            setCompletion(id, allowed).andExpect(status().isOk()).andExpect(jsonPath("$.completionNodeId").value(id));
            setCompletion(null, allowed).andExpect(status().isOk()).andExpect(jsonPath("$.completionNodeId").isEmpty());
        }
        setCompletion(999L, owner).andExpect(status().isNotFound());
    }

    @Test
    void nothingFollowsCompletionNode() throws Exception {
        long before = addNode(Type.TASK);
        long last = addNode(Type.TASK);
        long after = addNode(Type.TASK);
        addEdge(before, last);
        addEdge(last, after);

        setCompletion(last, owner).andExpect(jsonPath("$.edges.length()").value(1))
                .andExpect(jsonPath("$.edges[0].sourceId").value(before));
        connect(last, after).andExpect(status().isConflict());
        connect(after, last).andExpect(status().isOk());

        // 別の項目に替えると、またつなげられる
        setCompletion(after, owner).andExpect(status().isOk());
        connect(last, after).andExpect(status().isOk());
    }

    @Test
    void projectFollowsCompletionNode() throws Exception {
        long event = addNode(Type.EVENT);
        long milestone = addNode(Type.MILESTONE);
        addEdge(event, milestone);
        setCompletion(milestone, owner).andExpect(jsonPath("$.projectStatus").value("PLANNING"));

        changeStatus(event, Status.DONE, owner).andExpect(jsonPath("$.projectStatus").value("COMPLETED"));
        changeStatus(event, Status.TODO, owner).andExpect(jsonPath("$.projectStatus").value("ACTIVE"));
        project.setStatus("CANCELLED");
        changeStatus(event, Status.DONE, owner).andExpect(jsonPath("$.projectStatus").value("CANCELLED"));
    }

    @Test
    void manuallyChosenProjectStatusIsKept() throws Exception {
        long event = addNode(Type.EVENT);
        setCompletion(event, owner);
        project.setStatus("COMPLETED");
        update(addNode(Type.TASK), "a", "[]", 0).andExpect(jsonPath("$.projectStatus").value("COMPLETED"));

        changeStatus(event, Status.DONE, owner).andExpect(status().isOk());
        project.setStatus("ACTIVE");
        update(event, "a", "[]", 0).andExpect(jsonPath("$.projectStatus").value("ACTIVE"));
    }

    @Test
    void deletedCompletionNodeIsForgottenWithoutChangingProject() throws Exception {
        long event = addNode(Type.EVENT);
        nodes.getFirst().changeStatus(Status.DONE);
        setCompletion(event, owner).andExpect(jsonPath("$.projectStatus").value("COMPLETED"));

        perform(delete(URL + "/nodes/" + event), owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.completionNodeId").isEmpty())
                .andExpect(jsonPath("$.projectStatus").value("COMPLETED"));
    }

    private ResultActions setCompletion(Long id, User actor) throws Exception {
        return perform(put(URL + "/completion").content("{\"nodeId\": %s}".formatted(id)), actor);
    }

    // ===== 順番 =====

    @Test
    void loopsAreRejected() throws Exception {
        long first = addNode(Type.TASK);
        long second = addNode(Type.TASK);
        long third = addNode(Type.TASK);

        connect(first, second).andExpect(status().isOk());
        connect(second, third).andExpect(status().isOk());
        connect(first, third).andExpect(status().isOk());
        connect(first, third).andExpect(status().isOk()); // 同じ順番は増えない
        connect(third, first).andExpect(status().isConflict());
        connect(first, first).andExpect(status().isConflict());
        assertEquals(3, edges.size());

        perform(delete(URL + "/edges/" + edges.getFirst().getId()), owner).andExpect(status().isOk());
        perform(delete(URL + "/edges/999"), owner).andExpect(status().isOk());
        assertEquals(2, edges.size());
    }

    private long addNode(Type type) {
        RoadmapNode node = new RoadmapNode(project, type);
        node.setTitle("node");
        return nodeRepository.save(node).getId();
    }

    /** member が担当し、進めているタスク */
    private long addWork() {
        long id = addNode(Type.TASK);
        RoadmapNode node = nodes.getLast();
        node.changeStatus(Status.IN_PROGRESS);
        assigneeRepository.save(new RoadmapAssignee(node, member));
        return id;
    }

    private FileMetadata addFile(Long id, boolean isPublic) {
        FileMetadata file = FileMetadata.builder().name("file" + id).user(member).isPublic(isPublic).build();
        file.setId(id);
        files.add(file);
        return file;
    }

    private ResultActions attach(long id, long fileId, User actor) throws Exception {
        return act(id, "deliverables", "{\"fileId\": %d}".formatted(fileId), actor);
    }

    private ResultActions review(long id, boolean approved, String comment, User actor) throws Exception {
        return act(id, "review", "{\"approved\": %s, \"comment\": %s, \"submittedAt\": \"%s\"}".formatted(
                approved,
                comment == null ? null : "\"" + comment + "\"",
                Optional.ofNullable(nodes.getFirst().getSubmittedAt()).orElse(Instant.EPOCH)), actor);
    }

    private ResultActions act(long id, String action, String body, User actor) throws Exception {
        return perform(post(URL + "/nodes/" + id + "/" + action).content(body), actor);
    }

    /** target がスクリプトなら、最初の入力につなぐ */
    private void addEdge(long sourceId, long targetId) {
        edgeRepository.save(new RoadmapEdge(
                nodeRepository.findById(sourceId).orElseThrow(), nodeRepository.findById(targetId).orElseThrow(),
                inputs.stream().filter(input -> input.getNode().getId() == targetId).findFirst().orElse(null)));
    }

    private ResultActions connect(long sourceId, long targetId) throws Exception {
        return perform(post(URL + "/edges")
                .content("{\"sourceId\": %d, \"targetId\": %d}".formatted(sourceId, targetId)), owner);
    }

    private ResultActions update(long id, String title, String assigneeIds, long version) throws Exception {
        return perform(put(URL + "/nodes/" + id).content(
                "{\"title\": \"%s\", \"assigneeIds\": %s, \"version\": %d}".formatted(title, assigneeIds, version)
        ), owner);
    }

    private ResultActions requireTags(long id, String tags, long version) throws Exception {
        return perform(put(URL + "/nodes/" + id).content(
                "{\"title\": \"a\", \"requiredTags\": %s, \"version\": %d}".formatted(tags, version)
        ), owner);
    }

    private ResultActions changeStatus(long id, Status status, User actor) throws Exception {
        return perform(put(URL + "/nodes/" + id + "/status").content("{\"status\": \"%s\"}".formatted(status)), actor);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, User actor) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).with(user(new SecurityUser(actor))));
    }

    private static String node(String title) {
        return """
                {"type": "TASK", "title": "%s", "position": {"x": 1, "y": 2}, "version": 0}
                """.formatted(title);
    }

    /** 保存と削除を list に反映する */
    private <T> void store(JpaRepository<T, Long> repository, List<T> list) {
        when(repository.save(any())).thenAnswer(invocation -> {
            T entity = invocation.getArgument(0);
            ReflectionTestUtils.setField(entity, "id", nextId++);
            list.add(entity);
            return entity;
        });
        when(repository.saveAll(anyIterable())).thenAnswer(invocation -> {
            invocation.<Iterable<T>>getArgument(0).forEach(repository::save);
            return list;
        });
        doAnswer(invocation -> list.remove(invocation.<T>getArgument(0))).when(repository).delete(any());
        doAnswer(invocation -> {
            invocation.<Iterable<T>>getArgument(0).forEach(list::remove);
            return null;
        }).when(repository).deleteAll(anyIterable());
    }

    private User createUser(Long id, String role) {
        User user = new User("user" + id + "@example.com", "x", "User " + id, List.of(new Role(id, role, role)));
        user.setId(id);
        user.setUsername("user" + id);
        user.setEnabled(true);
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        return user;
    }
}
