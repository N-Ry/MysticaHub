package com.github.n_ry.backend.minecraft_server.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.config.SecurityConfig;
import com.github.n_ry.backend.minecraft_server.dto.DiskUsage;
import com.github.n_ry.backend.minecraft_server.service.DiskUsageService;
import com.github.n_ry.backend.user.model.Role;
import com.github.n_ry.backend.user.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DiskUsageController.class)
@Import({SecurityConfig.class, RoleChecker.class})
class DiskUsagePermissionTest {
    private static final String URL = "/api/server/storage";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private DiskUsageService service;
    @MockitoBean
    private UserDetailsService userDetailsService;

    @BeforeEach
    void setUp() throws Exception {
        when(service.usage()).thenReturn(new DiskUsage(100, 40, new DiskUsage.Breakdown(10, 20, 5, Instant.EPOCH)));
    }

    @Test
    void anonymousUsersCannotSeeDiskUsage() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isForbidden());
    }

    @Test
    void guestsSeeOnlyTotals() throws Exception {
        mvc.perform(get(URL).with(role("GUEST")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(100))
                .andExpect(jsonPath("$.used").value(40))
                .andExpect(jsonPath("$.breakdown").doesNotExist());
    }

    @Test
    void moderatorsAndAdminsSeeBreakdown() throws Exception {
        for (String role : List.of("MODERATOR", "ADMIN")) {
            mvc.perform(get(URL).with(role(role)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.breakdown.backups").value(20));
        }
    }

    private static RequestPostProcessor role(String name) {
        return user(new SecurityUser(new User("t@example.com", "x", "tester", List.of(new Role(1L, name, name)))));
    }
}
