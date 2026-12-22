package com.github.n_ry.backend.storage.controller;

import com.github.n_ry.backend.api.discord.DiscordService;
import com.github.n_ry.backend.api.discord.DiscordUploadResponse;
import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.CustomUserDetailsService;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.config.SecurityConfig;
import com.github.n_ry.backend.project.model.Project;
import com.github.n_ry.backend.project.model.ProjectMember;
import com.github.n_ry.backend.project.repository.ProjectMemberRepository;
import com.github.n_ry.backend.project.repository.ProjectRepository;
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
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StorageController.class)
@Import({SecurityConfig.class, RoleChecker.class, CustomUserDetailsService.class, StorageService.class})
class StorageVersionsTest {
    private static final String URL = "/api/storage/files/10/versions";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private UserRepository users;
    @MockitoBean
    private FileMetadataRepository files;
    @MockitoBean
    private ProjectRepository projects;
    @MockitoBean
    private ProjectMemberRepository members;
    @MockitoBean
    private DiscordService discord;

    private User uploader;
    private User member;

    @BeforeEach
    void setUp() throws Exception {
        uploader = save(1L, "steve", "GUEST");
        member = save(2L, "alex", "GUEST");
        Project project = new Project("castle", null);
        project.setId(5L);

        FileMetadata file = FileMetadata.builder().name("pack.zip").user(uploader).project(project)
                .version(1000).seriesId(10L).isPublic(true).tags(List.of()).build();
        file.setId(10L);
        when(files.findById(10L)).thenReturn(Optional.of(file));
        when(files.findSeries(10L)).thenReturn(List.of(file));
        when(files.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(projects.findById(5L)).thenReturn(Optional.of(project));
        when(members.findByProject(5L)).thenReturn(List.of(new ProjectMember(project, member, ProjectMember.Role.MEMBER)));
        when(discord.upload(any())).thenReturn(new DiscordUploadResponse("url", "1"));
    }

    @Test
    void loginIsRequired() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isForbidden());
        post(null).andExpect(status().isForbidden());
        mvc.perform(get("/api/storage/files/version-candidates").param("name", "pack.zip"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(files, discord);
    }

    @Test
    void projectMembersUploaderAndAdminsAddVersions() throws Exception {
        for (User allowed : List.of(uploader, member, save(3L, "boss", "ADMIN"))) {
            post(allowed).andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("pack_v2.zip"))
                    .andExpect(jsonPath("$.version").value(1001))
                    .andExpect(jsonPath("$.projectName").value("castle"));
            mvc.perform(get(URL).with(user(new SecurityUser(allowed))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.canAddVersion").value(true));
        }
    }

    @Test
    void candidatesOnlyIncludeFilesTheUserCanAddVersionsTo() throws Exception {
        FileMetadata file = files.findById(10L).orElseThrow();
        when(files.findVisibleByNamePrefix(any(), any(), anyBoolean(), any())).thenReturn(List.of(file));

        for (User allowed : List.of(member, save(3L, "boss", "ADMIN"))) {
            mvc.perform(get("/api/storage/files/version-candidates").param("name", "pack_v2.zip")
                            .with(user(new SecurityUser(allowed))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].id").value(10));
        }
        for (User denied : List.of(save(4L, "guest", "GUEST"), save(5L, "mod", "MODERATOR"))) {
            mvc.perform(get("/api/storage/files/version-candidates").param("name", "pack_v2.zip")
                            .with(user(new SecurityUser(denied))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
        }
    }

    @Test
    void outsidersCannotAddVersionsOfAnyRole() throws Exception {
        for (User denied : List.of(save(4L, "guest", "GUEST"), save(5L, "mod", "MODERATOR"))) {
            post(denied).andExpect(status().isForbidden());
            mvc.perform(get(URL).with(user(new SecurityUser(denied))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.canAddVersion").value(false))
                    .andExpect(jsonPath("$.versions[0].name").value("pack.zip"));
        }
        verifyNoInteractions(discord);
        verify(files, never()).save(any());
    }

    private ResultActions post(User actor) throws Exception {
        var request = multipart(URL)
                .file(new MockMultipartFile("file", "pack_v2.zip", "application/zip", new byte[]{1}))
                .file(new MockMultipartFile("meta", "", MediaType.APPLICATION_JSON_VALUE,
                        "{\"name\": \"pack_v2.zip\", \"version\": 1001, \"comment\": \"fix\"}"
                                .getBytes(StandardCharsets.UTF_8)));
        return mvc.perform(actor == null ? request : request.with(user(new SecurityUser(actor))));
    }

    private User save(Long id, String username, String role) {
        User user = new User(username + "@example.com", "x", username, List.of(new Role(id, role, role)));
        user.setId(id);
        user.setUsername(username);
        user.setEnabled(true);
        when(users.findByUsername(username)).thenReturn(Optional.of(user));
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        return user;
    }
}
