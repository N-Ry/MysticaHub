package com.github.n_ry.backend.world_override.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.config.SecurityConfig;
import com.github.n_ry.backend.user.model.Role;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.world_override.service.WorldOverrideService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(WorldOverrideController.class)
@Import(SecurityConfig.class)
class WorldOverridePermissionTest {
    private static final String OVERRIDES = "/api/server/overrides";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private WorldOverrideService overrideService;
    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(get(OVERRIDES)).andExpect(status().isForbidden());
    }

    @Test
    void onlyAdminsApproveAndApply() throws Exception {
        for (String role : List.of("GUEST", "MODERATOR")) {
            expect(json(post(OVERRIDES + "/1/review"), "{\"approve\":true}"), role, 403);
            expect(json(post(OVERRIDES + "/1/apply"), "{\"worldName\":\"world\"}"), role, 403);
        }
        expect(json(post(OVERRIDES + "/1/review"), "{\"approve\":true}"), "ADMIN", 204);
        expect(json(post(OVERRIDES + "/1/apply"), "{\"worldName\":\"world\"}"), "ADMIN", 202);
    }

    @Test
    void anyoneProposes() throws Exception {
        expect(json(post(OVERRIDES), "{\"title\":\"a\",\"size\":8}"), "GUEST", 201);
        expect(put(OVERRIDES + "/1/file?offset=16").contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(new byte[8]), "GUEST", 204);
        verify(overrideService).upload(eq(1L), eq(16L), any(), any());
        expect(post(OVERRIDES + "/1/submit"), "GUEST", 202);
    }

    private void expect(MockHttpServletRequestBuilder request, String role, int expected) throws Exception {
        SecurityUser member = new SecurityUser(
                new User("t@example.com", "x", "tester", List.of(new Role(1L, role, role))));
        mvc.perform(request.with(user(member))).andExpect(status().is(expected));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
