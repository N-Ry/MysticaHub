package com.github.n_ry.backend.storage.controller;

import com.github.n_ry.backend.api.discord.DiscordService;
import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.CustomUserDetailsService;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.config.SecurityConfig;
import com.github.n_ry.backend.project.repository.ProjectMemberRepository;
import com.github.n_ry.backend.project.repository.ProjectRepository;
import com.github.n_ry.backend.storage.repository.FileMetadataRepository;
import com.github.n_ry.backend.storage.service.StorageService;
import com.github.n_ry.backend.user.model.Role;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StorageController.class)
@Import({SecurityConfig.class, RoleChecker.class, CustomUserDetailsService.class, StorageService.class})
class StorageUploadersTest {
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

    @Test
    void loginIsRequired() throws Exception {
        mvc.perform(get("/api/storage/uploaders")).andExpect(status().isForbidden());
        verifyNoInteractions(files);
    }

    @Test
    void onlyAdminsSeeUploadersOfAllFiles() throws Exception {
        assertListed(save(1L, "steve", "GUEST"), false);
        assertListed(save(2L, "alex", "MODERATOR"), false);
        assertListed(save(3L, "boss", "ADMIN"), true);
    }

    private void assertListed(User viewer, boolean isAdmin) throws Exception {
        User bob = new User("bob@example.com", "x", "Bob", List.of(new Role(1L, "GUEST", "Guest")));
        bob.setUsername("bob");
        when(files.findUploaders(viewer.getId(), isAdmin)).thenReturn(List.of(bob));

        mvc.perform(get("/api/storage/uploaders").with(user(new SecurityUser(viewer))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].username").value("bob"))
                .andExpect(jsonPath("$[0].displayName").value("Bob"))
                .andExpect(jsonPath("$[0].role").value("Guest"))
                .andExpect(jsonPath("$[0].email").doesNotExist());
        verify(files).findUploaders(viewer.getId(), isAdmin);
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
