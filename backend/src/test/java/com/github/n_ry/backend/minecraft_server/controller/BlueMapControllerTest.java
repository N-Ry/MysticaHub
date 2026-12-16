package com.github.n_ry.backend.minecraft_server.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.config.SecurityConfig;
import com.github.n_ry.backend.minecraft_server.dto.BlueMapResource;
import com.github.n_ry.backend.minecraft_server.service.BlueMapService;
import com.github.n_ry.backend.user.model.Role;
import com.github.n_ry.backend.user.model.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(BlueMapController.class)
@Import({SecurityConfig.class, RoleChecker.class})
class BlueMapControllerTest {
    private static final String MAP = "/api/server/bluemap/";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private BlueMapService mapService;
    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    void onlyLoggedInUsersViewMap() throws Exception {
        when(mapService.fetch(eq("/"), any())).thenAnswer(call -> page(Map.of("ETag", "abc")));

        mvc.perform(get(MAP)).andExpect(status().isForbidden());
        verifyNoInteractions(mapService);

        for (String role : List.of("GUEST", "MODERATOR", "ADMIN")) {
            mvc.perform(get(MAP).with(role(role)))
                    .andExpect(status().isOk())
                    .andExpect(content().string("page"))
                    .andExpect(header().string("ETag", "abc"))
                    .andExpect(header().string("Cache-Control", "private, no-cache"));
        }
        mvc.perform(post(MAP).with(role("ADMIN"))).andExpect(status().isMethodNotAllowed());
    }

    @Test
    void doesNotPassCredentialsToBlueMap() throws Exception {
        when(mapService.fetch(any(), any())).thenReturn(page(Map.of()));

        mvc.perform(get(MAP + "settings.json").with(role("GUEST"))
                        .header("Cookie", "JSESSIONID=x").header("Accept-Encoding", "gzip"))
                .andExpect(header().string("Cache-Control", "private, max-age=300"));
        verify(mapService).fetch("/settings.json", Map.of("Accept-Encoding", "gzip"));
    }

    @Test
    void onlyMapCanBeFramedBySameOrigin() throws Exception {
        when(mapService.fetch(any(), any())).thenReturn(page(Map.of()));

        mvc.perform(get(MAP).with(role("GUEST"))).andExpect(header().string("X-Frame-Options", "SAMEORIGIN"));
        mvc.perform(get("/api/server/status").with(role("GUEST"))).andExpect(header().string("X-Frame-Options", "DENY"));
    }

    @Test
    void reportsUnavailableWhileServerIsStopped() throws Exception {
        when(mapService.fetch(any(), any())).thenThrow(new IOException("Connection refused"));

        mvc.perform(get(MAP + "settings.json").with(role("GUEST"))).andExpect(status().isServiceUnavailable());
    }

    @Test
    void addsTrailingSlashForRelativePaths() throws Exception {
        mvc.perform(get("/api/server/bluemap").with(role("GUEST"))).andExpect(redirectedUrl(MAP));
    }

    private static BlueMapResource page(Map<String, String> headers) {
        return new BlueMapResource(200, headers, new ByteArrayInputStream("page".getBytes()));
    }

    private static RequestPostProcessor role(String name) {
        return user(new SecurityUser(new User("t@example.com", "x", "tester", List.of(new Role(1L, name, name)))));
    }
}
