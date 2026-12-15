package com.github.n_ry.backend.world_change.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.config.SecurityConfig;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskException;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskRunner;
import com.github.n_ry.backend.user.model.Role;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.world_change.service.WorldChangeService;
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
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(WorldChangeController.class)
@Import(SecurityConfig.class)
class WorldChangePermissionTest {
    private static final String CHANGES = "/api/server/changes";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private WorldChangeService changeService;
    @MockitoBean
    private WorldTaskRunner taskRunner;
    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(get(CHANGES)).andExpect(status().isForbidden());
    }

    @Test
    void onlyModeratorsReview() throws Exception {
        expect(json(post(CHANGES + "/1/review"), "{\"approve\":true}"), "GUEST", 403);
        expect(json(post(CHANGES + "/1/review"), "{\"approve\":true}"), "MODERATOR", 204);
        expect(post(CHANGES + "/1/check"), "GUEST", 403);
        expect(post(CHANGES + "/1/check"), "MODERATOR", 202);
    }

    @Test
    void onlyAdminsMergeAndRevert() throws Exception {
        expect(json(post(CHANGES + "/merge"), "{\"ids\":[1]}"), "MODERATOR", 403);
        expect(json(post(CHANGES + "/merge"), "{\"ids\":[1]}"), "ADMIN", 202);
        expect(post(CHANGES + "/1/revert"), "MODERATOR", 403);
        expect(post(CHANGES + "/1/revert"), "ADMIN", 202);
    }

    @Test
    void anyoneReservesAndUploads() throws Exception {
        expect(put(CHANGES + "/1/regions/region?x=-1&z=0").contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(new byte[8]), "GUEST", 204);
        verify(changeService).saveRegion(eq(1L), eq("region"), eq(-1), eq(0), any(), any());
    }

    @Test
    void returnsErrorCode() throws Exception {
        when(changeService.create(any(), any()))
                .thenThrow(new WorldTaskException(WorldErrorCode.OVERLAP, "重なっています"));

        mvc.perform(json(post(CHANGES), "{\"title\":\"a\",\"dimension\":\"OVERWORLD\",\"x1\":0,\"z1\":0,\"x2\":1,\"z2\":1}")
                        .with(user(member("GUEST"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OVERLAP"));
    }

    private void expect(MockHttpServletRequestBuilder request, String role, int expected) throws Exception {
        mvc.perform(request.with(user(member(role)))).andExpect(status().is(expected));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static SecurityUser member(String role) {
        return new SecurityUser(new User("t@example.com", "x", "tester", List.of(new Role(1L, role, role))));
    }
}
