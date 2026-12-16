package com.github.n_ry.backend.profile;

import com.github.n_ry.backend.auth.controller.AccountExceptionHandler;
import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.CustomUserDetailsService;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.config.SecurityConfig;
import com.github.n_ry.backend.profile.controller.ProfileController;
import com.github.n_ry.backend.profile.model.UserAvatar;
import com.github.n_ry.backend.profile.repository.UserAvatarRepository;
import com.github.n_ry.backend.profile.service.ProfileService;
import com.github.n_ry.backend.storage.repository.FileMetadataRepository;
import com.github.n_ry.backend.storage.service.StorageService;
import com.github.n_ry.backend.user.model.Role;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.user.repository.UserRepository;
import com.github.n_ry.backend.world_change.model.ChunkArea;
import com.github.n_ry.backend.world_change.model.WorldChange;
import com.github.n_ry.backend.world_change.repository.WorldChangeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProfileController.class)
@Import({SecurityConfig.class, RoleChecker.class, CustomUserDetailsService.class, ProfileService.class, AccountExceptionHandler.class})
class ProfileTest {
    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private UserRepository users;
    @MockitoBean
    private UserAvatarRepository avatars;
    @MockitoBean
    private FileMetadataRepository files;
    @MockitoBean
    private WorldChangeRepository changes;
    @MockitoBean
    private StorageService storage;

    private User steve;
    private User moderator;
    private User admin;

    @BeforeEach
    void setUp() {
        steve = save(1L, "steve", "GUEST");
        moderator = save(2L, "alex", "MODERATOR");
        admin = save(3L, "boss", "ADMIN");
        when(storage.searchFiles(any(), any(), any(), any(), anyInt(), anyInt(), any())).thenReturn(new PageImpl<>(List.of()));
    }

    @Test
    void loginIsRequired() throws Exception {
        mvc.perform(get("/api/profiles/steve")).andExpect(status().isForbidden());
        mvc.perform(put("/api/profiles/me").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void everyRoleCanViewProfiles() throws Exception {
        when(files.countPublicByUser(1L)).thenReturn(4L);
        when(changes.countByAuthorIdAndStatus(1L, WorldChange.Status.MERGED)).thenReturn(2L);
        when(changes.sumChangedBlocks(1L, WorldChange.Status.MERGED)).thenReturn(300L);
        when(changes.findTop5ByAuthorIdOrderByIdDesc(1L)).thenReturn(List.of(
                new WorldChange("時計塔", WorldChange.Dimension.OVERWORLD, new ChunkArea(0, 0, 1, 1), steve)
        ));

        for (User viewer : List.of(steve, moderator, admin)) {
            view("Steve", viewer).andExpect(status().isOk())
                    .andExpect(jsonPath("$.address").value("steve@mystica.jp"))
                    .andExpect(jsonPath("$.role").value("GUEST"))
                    .andExpect(jsonPath("$.own").value(viewer == steve))
                    .andExpect(jsonPath("$.stats.publicFiles").value(4))
                    .andExpect(jsonPath("$.stats.mergedChanges").value(2))
                    .andExpect(jsonPath("$.stats.changedBlocks").value(300))
                    .andExpect(jsonPath("$.changes[0].title").value("時計塔"))
                    .andExpect(jsonPath("$.locked").doesNotExist())
                    .andExpect(jsonPath("$.lastLoginAt").doesNotExist());
        }
    }

    @Test
    void filesAreLimitedToWhatTheViewerCanSee() throws Exception {
        view("steve", moderator).andExpect(status().isOk());

        verify(storage).searchFiles(
                any(), any(), any(), argThat(filter -> "steve".equals(filter.uploader())), eq(0), eq(5),
                argThat(viewer -> viewer.getUser() == moderator)
        );
    }

    @Test
    void emailIsHiddenUnlessMadePublic() throws Exception {
        view("steve", steve).andExpect(jsonPath("$.email").value(steve.getEmail()));
        for (User other : List.of(moderator, admin)) {
            view("steve", other).andExpect(jsonPath("$.email").isEmpty());
        }

        steve.setEmailPublic(true);
        view("steve", moderator).andExpect(jsonPath("$.email").value(steve.getEmail()));
    }

    @Test
    void pendingUsersAreVisibleOnlyToAdmins() throws Exception {
        steve.setEnabled(false);

        view("steve", moderator).andExpect(status().isNotFound());
        view("steve", admin).andExpect(status().isOk());
        view("nobody", admin).andExpect(status().isNotFound());
    }

    @Test
    void onlyOwnProfileIsUpdated() throws Exception {
        update("{\"bio\":\" hello \",\"minecraftName\":\"Steve_01\",\"emailPublic\":true}").andExpect(status().isNoContent());
        verify(users).updateProfile(1L, "hello", "Steve_01", null, true);

        // 任意の項目なので、空にもできる
        update("{\"bio\":\"\",\"minecraftName\":\" \",\"emailPublic\":false}").andExpect(status().isNoContent());
        verify(users).updateProfile(1L, null, null, null, false);
    }

    @Test
    void invalidValuesAreRejected() throws Exception {
        update("{\"bio\":\"%s\",\"emailPublic\":false}".formatted("a".repeat(201))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_BIO"));
        for (String invalid : List.of("ab", "a".repeat(17), "ste ve", "ste-ve")) {
            update("{\"minecraftName\":\"%s\",\"emailPublic\":false}".formatted(invalid)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("INVALID_MINECRAFT_NAME"));
        }
        verify(users, never()).updateProfile(any(), any(), any(), any(), anyBoolean());
    }

    @Test
    void linksAreSavedAndReturned() throws Exception {
        update("{\"links\":[\" https://github.com/steve \",\"\",\"http://example.com/a?b=c\",\"https://github.com/steve\"],\"emailPublic\":false}")
                .andExpect(status().isNoContent());
        verify(users).updateProfile(1L, null, null, "https://github.com/steve\nhttp://example.com/a?b=c", false);

        view("steve", moderator).andExpect(jsonPath("$.links").isEmpty());
        steve.setLinks("https://github.com/steve\nhttp://example.com/a?b=c");
        view("steve", moderator).andExpect(jsonPath("$.links.length()").value(2))
                .andExpect(jsonPath("$.links[0]").value("https://github.com/steve"));
    }

    @Test
    void unsafeLinksAreRejected() throws Exception {
        for (String invalid : List.of(
                "javascript:alert(1)", "data:text/html,x", "//example.com", "github.com/steve", "https://",
                "https://github.com@evil.example", "https://example.com/a b", "https://a.example/\\nhttps://b.example",
                "https://example.com/" + "a".repeat(200)
        )) {
            update("{\"links\":[\"%s\"],\"emailPublic\":false}".formatted(invalid)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("INVALID_LINK"));
        }
        update("{\"links\":[\"https://a.jp/1\",\"https://a.jp/2\",\"https://a.jp/3\",\"https://a.jp/4\",\"https://a.jp/5\",\"https://a.jp/6\"],\"emailPublic\":false}")
                .andExpect(status().isBadRequest());
        verify(users, never()).updateProfile(any(), any(), any(), any(), anyBoolean());
    }

    @Test
    void avatarIsRedrawnAsSquarePng() throws Exception {
        for (String format : List.of("png", "jpg")) {
            upload(image(format, 400, 300)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.avatarUrl").value(startsWith("/api/profiles/steve/avatar?v=")));
        }
        verify(users, times(2)).updateAvatarVersion(eq(1L), anyLong());
        verify(avatars, times(2)).save(argThat(avatar -> {
            BufferedImage saved = read(avatar.getImage());
            return avatar.getUserId() == 1L && saved.getWidth() == 256 && saved.getHeight() == 256;
        }));
    }

    @Test
    void invalidAvatarsAreRejected() throws Exception {
        byte[] png = image("png", 300, 300);

        for (byte[] invalid : List.of(
                new byte[0], "<svg onload=alert(1)>".getBytes(), Arrays.copyOf(png, 40),
                image("gif", 10, 10), image("png", 1025, 10), Arrays.copyOf(png, 2 * 1024 * 1024 + 1)
        )) {
            upload(invalid).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("INVALID_AVATAR"));
        }
        verify(avatars, never()).save(any());
        verify(users, never()).updateAvatarVersion(any(), any());
    }

    @Test
    void avatarFollowsProfileVisibility() throws Exception {
        when(avatars.findById(1L)).thenReturn(Optional.of(new UserAvatar(1L, new byte[]{1, 2})));

        mvc.perform(get("/api/profiles/steve/avatar")).andExpect(status().isForbidden());
        view("steve/avatar", moderator).andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(new byte[]{1, 2}))
                .andExpect(header().string("Cache-Control", "max-age=31536000, private"));
        view("alex/avatar", steve).andExpect(status().isNotFound());

        steve.setEnabled(false);
        view("steve/avatar", moderator).andExpect(status().isNotFound());
        view("steve/avatar", admin).andExpect(status().isOk());
    }

    @Test
    void onlyOwnAvatarIsDeleted() throws Exception {
        steve.setAvatarVersion(1L);

        mvc.perform(delete("/api/profiles/me/avatar")).andExpect(status().isForbidden());
        mvc.perform(delete("/api/profiles/me/avatar").with(user(new SecurityUser(steve)))).andExpect(status().isNoContent());

        verify(avatars).deleteById(1L);
        verify(users).updateAvatarVersion(1L, null);
        assertNull(steve.getAvatarUrl());
    }

    private ResultActions upload(byte[] source) throws Exception {
        return mvc.perform(multipart(HttpMethod.PUT, "/api/profiles/me/avatar")
                .file(new MockMultipartFile("file", source)).with(user(new SecurityUser(steve))));
    }

    private static byte[] image(String format, int width, int height) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, output);
        return output.toByteArray();
    }

    private static BufferedImage read(byte[] source) {
        try {
            return ImageIO.read(new ByteArrayInputStream(source));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private ResultActions view(String username, User viewer) throws Exception {
        return mvc.perform(get("/api/profiles/" + username).with(user(new SecurityUser(viewer))));
    }

    private ResultActions update(String body) throws Exception {
        return mvc.perform(put("/api/profiles/me").with(user(new SecurityUser(steve)))
                .contentType(MediaType.APPLICATION_JSON).content(body));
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
