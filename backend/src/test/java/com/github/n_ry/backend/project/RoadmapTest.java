package com.github.n_ry.backend.project;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.CustomUserDetailsService;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.config.SecurityConfig;
import com.github.n_ry.backend.project.controller.RoadmapController;
import com.github.n_ry.backend.project.model.Project;
import com.github.n_ry.backend.project.model.ProjectMember;
import com.github.n_ry.backend.project.model.RoadmapAssignee;
import com.github.n_ry.backend.project.model.RoadmapEdge;
import com.github.n_ry.backend.project.model.RoadmapNode;
import com.github.n_ry.backend.project.model.RoadmapNode.Status;
import com.github.n_ry.backend.project.model.RoadmapNode.Type;
import com.github.n_ry.backend.project.repository.ProjectMemberRepository;
import com.github.n_ry.backend.project.repository.ProjectRepository;
import com.github.n_ry.backend.project.repository.RoadmapAssigneeRepository;
import com.github.n_ry.backend.project.repository.RoadmapEdgeRepository;
import com.github.n_ry.backend.project.repository.RoadmapNodeRepository;
import com.github.n_ry.backend.project.service.ProjectAccessPolicy;
import com.github.n_ry.backend.project.service.RoadmapService;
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
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.doAnswer;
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
        RoadmapService.class, ProjectAccessPolicy.class
})
class RoadmapTest {
    private static final String URL = "/api/projects/10/roadmap";

    @Autowired
    private MockMvc mvc;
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
    private RoadmapAssigneeRepository assigneeRepository;

    private final List<RoadmapNode> nodes = new ArrayList<>();
    private final List<RoadmapEdge> edges = new ArrayList<>();
    private final List<RoadmapAssignee> assignees = new ArrayList<>();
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
        store(assigneeRepository, assignees);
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
    void deletingNodeRemovesItsEdgesAndAssignees() throws Exception {
        long first = addNode(Type.TASK);
        long second = addNode(Type.TASK);
        long third = addNode(Type.TASK);
        addEdge(first, second);
        addEdge(second, third);
        addEdge(first, third);
        assigneeRepository.save(new RoadmapAssignee(nodes.get(1), member));

        perform(delete(URL + "/nodes/" + second), owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes.length()").value(2))
                .andExpect(jsonPath("$.edges.length()").value(1));
        assertTrue(assignees.isEmpty());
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

    private void addEdge(long sourceId, long targetId) {
        edgeRepository.save(new RoadmapEdge(
                nodeRepository.findById(sourceId).orElseThrow(), nodeRepository.findById(targetId).orElseThrow()));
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
