package com.github.n_ry.backend.project;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.CustomUserDetailsService;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.config.SecurityConfig;
import com.github.n_ry.backend.notification.model.NotificationType;
import com.github.n_ry.backend.notification.service.NotificationEvent;
import com.github.n_ry.backend.project.controller.ProjectController;
import com.github.n_ry.backend.project.dto.ProjectProgress;
import com.github.n_ry.backend.project.model.Project;
import com.github.n_ry.backend.project.model.ProjectMember;
import com.github.n_ry.backend.project.repository.ProjectMemberRepository;
import com.github.n_ry.backend.project.repository.ProjectRepository;
import com.github.n_ry.backend.project.repository.RoadmapAssigneeRepository;
import com.github.n_ry.backend.project.repository.RoadmapDeliverableRepository;
import com.github.n_ry.backend.project.repository.RoadmapEdgeRepository;
import com.github.n_ry.backend.project.repository.RoadmapNodeRepository;
import com.github.n_ry.backend.project.repository.RoadmapScriptInputRepository;
import com.github.n_ry.backend.project.service.ProjectAccessPolicy;
import com.github.n_ry.backend.project.service.ProjectService;
import com.github.n_ry.backend.project.service.RoadmapNotifier;
import com.github.n_ry.backend.storage.repository.FileMetadataRepository;
import com.github.n_ry.backend.user.model.Role;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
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
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProjectController.class)
@Import({
        SecurityConfig.class, RoleChecker.class, CustomUserDetailsService.class,
        ProjectService.class, RoadmapNotifier.class, ProjectAccessPolicy.class
})
@RecordApplicationEvents
class ProjectTest {
    private static final String URL = "/api/projects/10";
    private static final String AS_MEMBER = "{\"role\": \"MEMBER\"}";
    private static final String AS_MANAGER = "{\"role\": \"MANAGER\"}";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ApplicationEvents events;
    @MockitoBean
    private UserRepository users;
    @MockitoBean
    private ProjectRepository projects;
    @MockitoBean
    private ProjectMemberRepository members;
    @MockitoBean
    private FileMetadataRepository files;
    @MockitoBean
    private RoadmapNodeRepository nodes;
    @MockitoBean
    private RoadmapScriptInputRepository scriptInputs;
    @MockitoBean
    private RoadmapEdgeRepository edges;
    @MockitoBean
    private RoadmapAssigneeRepository assignees;
    @MockitoBean
    private RoadmapDeliverableRepository deliverables;

    private final List<ProjectMember> saved = new ArrayList<>();
    private Project project;
    private User owner;
    private User manager;
    private User member;
    private User outsider;
    private User moderator;
    private User admin;

    @BeforeEach
    void setUp() {
        owner = save(1L, "GUEST");
        manager = save(2L, "GUEST");
        member = save(3L, "GUEST");
        outsider = save(4L, "GUEST");
        moderator = save(5L, "MODERATOR");
        admin = save(6L, "ADMIN");

        project = new Project("castle", owner);
        project.setId(10L);
        saved.add(new ProjectMember(project, manager, ProjectMember.Role.MANAGER));
        saved.add(new ProjectMember(project, member, ProjectMember.Role.MEMBER));

        when(projects.findById(10L)).thenReturn(Optional.of(project));
        when(projects.findForUpdate(10L)).thenReturn(Optional.of(project));
        when(projects.findAllNewestFirst()).thenReturn(List.of(project));
        when(projects.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(members.findByProject(10L)).thenAnswer(invocation -> List.copyOf(saved));
        when(members.findAllWithUser()).thenAnswer(invocation -> List.copyOf(saved));
        when(members.save(any())).thenAnswer(invocation -> {
            saved.add(invocation.getArgument(0));
            return invocation.getArgument(0);
        });
        doAnswer(invocation -> saved.remove(invocation.<ProjectMember>getArgument(0))).when(members).delete(any());
        when(users.findByEnabledTrueAndLockedFalse())
                .thenReturn(List.of(owner, manager, member, outsider, moderator, admin));
    }

    // ===== 閲覧と作成 =====

    @Test
    void loginIsRequired() throws Exception {
        mvc.perform(get("/api/projects")).andExpect(status().isForbidden());
        mvc.perform(post("/api/projects").contentType(MediaType.APPLICATION_JSON).content(body("a", 0)))
                .andExpect(status().isForbidden());
        mvc.perform(delete(URL)).andExpect(status().isForbidden());
        verifyNoInteractions(projects, members);
    }

    @Test
    void everyoneSeesProjectsWithoutPrivateAccountDetails() throws Exception {
        ProjectProgress progress = new ProjectProgress(10L, 4, 3);
        when(nodes.countTasks()).thenReturn(List.of(progress));
        when(nodes.countTasks(10L)).thenReturn(Optional.of(progress));

        for (String url : List.of("/api/projects", URL)) {
            String root = url.equals(URL) ? "$" : "$[0]";

            perform(get(url), outsider).andExpect(status().isOk())
                    .andExpect(jsonPath(root + ".owner.username").value("user1"))
                    .andExpect(jsonPath(root + ".owner.email").doesNotExist())
                    .andExpect(jsonPath(root + ".owner.password").doesNotExist())
                    .andExpect(jsonPath(root + ".members.length()").value(2))
                    .andExpect(jsonPath(root + ".progress.total").value(4))
                    .andExpect(jsonPath(root + ".progress.done").value(3))
                    .andExpect(jsonPath(root + ".joined").value(false))
                    .andExpect(jsonPath(root + ".canEdit").value(false));
        }
        perform(get("/api/projects/99"), outsider).andExpect(status().isNotFound());
    }

    @Test
    void permissionsAreReportedToTheViewer() throws Exception {
        assertPermissions(owner, true, true, true);
        assertPermissions(manager, true, true, false);
        assertPermissions(member, true, false, false);
        assertPermissions(moderator, false, false, false);
        assertPermissions(admin, false, true, true);
    }

    @Test
    void creatorBecomesOwner() throws Exception {
        perform(post("/api/projects").content(body(" tower ", 0)), outsider)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("tower"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.owner.id").value(4))
                .andExpect(jsonPath("$.canAdminister").value(true));
    }

    @Test
    void invalidValuesAreRejected() throws Exception {
        for (String invalid : List.of(
                body(" ", 0),
                body("a".repeat(101), 0),
                "{\"name\": \"a\"}",
                "{\"name\": \"a\", \"status\": \"UNKNOWN\"}",
                "{\"name\": \"a\", \"status\": \"ACTIVE\", \"startDate\": \"2026-12-02\", \"dueDate\": \"2026-12-01\"}"
        )) {
            perform(post("/api/projects").content(invalid), owner).andExpect(status().isBadRequest());
        }
        verify(projects, never()).saveAndFlush(any());
    }

    // ===== 変更と削除 =====

    @Test
    void onlyOwnerManagersAndAdminsUpdate() throws Exception {
        for (User denied : List.of(member, outsider, moderator)) {
            perform(put(URL).content(body("x", 0)), denied).andExpect(status().isForbidden());
        }
        assertEquals("castle", project.getName());

        for (User allowed : List.of(owner, manager, admin)) {
            perform(put(URL).content(body("by " + allowed.getId(), 0)), allowed).andExpect(status().isOk());
            assertEquals("by " + allowed.getId(), project.getName());
        }
    }

    @Test
    void updateBasedOnOldContentIsRejected() throws Exception {
        project.setVersion(1);

        perform(put(URL).content(body("x", 0)), owner).andExpect(status().isConflict());
        assertEquals("castle", project.getName());
    }

    @Test
    void onlyOwnerAndAdminsDelete() throws Exception {
        for (User denied : List.of(manager, member, outsider, moderator)) {
            perform(delete(URL), denied).andExpect(status().isForbidden());
        }
        verify(projects, never()).delete(any());

        perform(delete(URL), owner).andExpect(status().isNoContent());
        perform(delete(URL), admin).andExpect(status().isNoContent());
        verify(files, times(2)).detachFromProject(10L);
        verify(deliverables, times(2)).deleteByProject(10L);
        verify(nodes, times(2)).deleteByProject(10L);
    }

    // ===== 参加者 =====

    @Test
    void candidatesAreShownOnlyToThoseWhoCanAdd() throws Exception {
        perform(get(URL + "/member-candidates"), member).andExpect(status().isForbidden());
        perform(get(URL + "/member-candidates"), manager).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains(4, 5, 6)))
                .andExpect(jsonPath("$[0].email").doesNotExist());
    }

    @Test
    void managersAddMembersButDoNotAppointManagers() throws Exception {
        perform(put(URL + "/members/4").content(AS_MEMBER), member).andExpect(status().isForbidden());
        perform(put(URL + "/members/4").content(AS_MANAGER), manager).andExpect(status().isForbidden());
        perform(put(URL + "/members/3").content(AS_MANAGER), manager).andExpect(status().isForbidden());
        // 自分を含め、管理者をメンバーに戻すことも、立ち上げユーザーに任せる
        perform(put(URL + "/members/2").content(AS_MEMBER), manager).andExpect(status().isForbidden());
        assertEquals(2, saved.size());

        perform(put(URL + "/members/4").content(AS_MEMBER), manager).andExpect(status().isOk())
                .andExpect(jsonPath("$.members.length()").value(3));
        perform(put(URL + "/members/3").content(AS_MANAGER), owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.members[1].role").value("MANAGER"));
        assertEquals(3, saved.size());
    }

    @Test
    void addedMembersAreToldButRoleChangesAreNot() throws Exception {
        perform(put(URL + "/members/4").content(AS_MANAGER), manager).andExpect(status().isForbidden());
        perform(put(URL + "/members/4").content(AS_MEMBER), manager).andExpect(status().isOk());
        perform(put(URL + "/members/4").content(AS_MANAGER), owner).andExpect(status().isOk());

        List<NotificationEvent> sent = events.stream(NotificationEvent.class).toList();
        assertEquals(1, sent.size());
        assertEquals(NotificationType.PROJECT_JOINED, sent.getFirst().type());
        assertEquals(4L, sent.getFirst().recipientId());
        assertEquals(10L, sent.getFirst().projectId());
        assertEquals(2L, sent.getFirst().actorId());
    }

    @Test
    void unavailableUsersAreNotAdded() throws Exception {
        outsider.setLocked(true);
        moderator.setEnabled(false);

        for (int id : List.of(4, 5, 99)) {
            perform(put(URL + "/members/" + id).content(AS_MEMBER), owner).andExpect(status().isNotFound());
        }
        perform(put(URL + "/members/1").content(AS_MEMBER), owner).andExpect(status().isConflict());
        perform(put(URL + "/members/6").content("{}"), owner).andExpect(status().isBadRequest());
        assertEquals(2, saved.size());
    }

    @Test
    void managersRemoveOnlyMembersAndAnyoneCanLeave() throws Exception {
        perform(delete(URL + "/members/2"), member).andExpect(status().isForbidden());
        saved.add(new ProjectMember(project, outsider, ProjectMember.Role.MANAGER));
        perform(delete(URL + "/members/4"), manager).andExpect(status().isForbidden());

        perform(delete(URL + "/members/4"), outsider).andExpect(status().isOk())
                .andExpect(jsonPath("$.joined").value(false));
        perform(delete(URL + "/members/3"), manager).andExpect(status().isOk());
        perform(delete(URL + "/members/2"), owner).andExpect(status().isOk());
        assertTrue(saved.isEmpty());
        for (long id : new long[]{2, 3, 4}) {
            verify(assignees).deleteByProjectAndUser(10L, id);
        }

        perform(delete(URL + "/members/1"), owner).andExpect(status().isNotFound());
    }

    @Test
    void previousOwnerStaysAsManager() throws Exception {
        perform(put(URL + "/owner/3"), manager).andExpect(status().isForbidden());
        perform(put(URL + "/owner/4"), owner).andExpect(status().isConflict()); // 参加していない

        perform(put(URL + "/owner/3"), owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.owner.id").value(3))
                .andExpect(jsonPath("$.members[1].user.id").value(1))
                .andExpect(jsonPath("$.members[1].role").value("MANAGER"))
                .andExpect(jsonPath("$.canEdit").value(true))
                .andExpect(jsonPath("$.canAdminister").value(false));
        assertEquals(2, saved.size());
    }

    private void assertPermissions(User viewer, boolean joined, boolean canEdit, boolean canAdminister) throws Exception {
        perform(get(URL), viewer)
                .andExpect(jsonPath("$.joined").value(joined))
                .andExpect(jsonPath("$.canEdit").value(canEdit))
                .andExpect(jsonPath("$.canAdminister").value(canAdminister));
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, User actor) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).with(user(new SecurityUser(actor))));
    }

    private static String body(String name, long version) {
        return """
                {"name": "%s", "status": "ACTIVE", "startDate": "2026-12-01", "dueDate": "2026-12-01", "version": %d}
                """.formatted(name, version);
    }

    private User save(Long id, String role) {
        User user = new User("user" + id + "@example.com", "x", "User " + id, List.of(new Role(id, role, role)));
        user.setId(id);
        user.setUsername("user" + id);
        user.setEnabled(true);
        when(users.findById(id)).thenReturn(Optional.of(user));
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        return user;
    }
}
