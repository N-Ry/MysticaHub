package com.github.n_ry.backend.minecraft_server.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.config.SecurityConfig;
import com.github.n_ry.backend.minecraft_server.dto.PluginCatalog;
import com.github.n_ry.backend.minecraft_server.dto.PluginOverview;
import com.github.n_ry.backend.minecraft_server.dto.WorldOperation;
import com.github.n_ry.backend.minecraft_server.service.DatapackService;
import com.github.n_ry.backend.minecraft_server.service.MinecraftFileService;
import com.github.n_ry.backend.minecraft_server.service.PluginCatalogService;
import com.github.n_ry.backend.minecraft_server.service.ServerJarStore;
import com.github.n_ry.backend.minecraft_server.service.PluginService;
import com.github.n_ry.backend.minecraft_server.service.ServerVersionService;
import com.github.n_ry.backend.minecraft_server.service.WorldBackupService;
import com.github.n_ry.backend.minecraft_server.service.WorldExportService;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskRunner;
import com.github.n_ry.backend.user.model.Role;
import com.github.n_ry.backend.user.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({WorldBackupController.class, MinecraftFileController.class, DatapackController.class, WorldExportController.class, PluginController.class, PluginCatalogController.class, ServerVersionController.class})
@Import({SecurityConfig.class, RoleChecker.class})
class ServerPermissionTest {
    private static final String BACKUP = "/api/server/backups/20260101T000000000Z_MANUAL.zip";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private WorldBackupService backupService;
    @MockitoBean
    private WorldTaskRunner taskRunner;
    @MockitoBean
    private WorldExportService exportService;
    @MockitoBean
    private DatapackService datapackService;
    @MockitoBean
    private MinecraftFileService fileService;
    @MockitoBean
    private PluginService pluginService;
    @MockitoBean
    private PluginCatalogService catalogService;
    @MockitoBean
    private ServerVersionService versionService;

    @MockitoBean
    private ServerJarStore jars;
    @MockitoBean
    private UserDetailsService userDetailsService;

    @BeforeEach
    void setUp() throws Exception {
        when(backupService.list()).thenReturn(List.of());
        when(taskRunner.getOperation()).thenReturn(WorldOperation.NONE);
        when(fileService.isInsideWorld(startsWith("world/"))).thenReturn(true);
    }

    @Test
    void onlyModeratorsCreateBackups() throws Exception {
        mvc.perform(post("/api/server/backups").with(role("GUEST"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/server/backups").with(role("MODERATOR"))).andExpect(status().isAccepted());
        mvc.perform(post("/api/server/backups").with(role("ADMIN"))).andExpect(status().isAccepted());
    }

    @Test
    void onlyModeratorsDownloadBackups(@TempDir Path temp) throws Exception {
        Path zip = Files.writeString(temp.resolve("20260101T000000000Z_MANUAL.zip"), "backup");
        when(backupService.getFile(zip.getFileName().toString())).thenReturn(zip);

        mvc.perform(get(BACKUP + "/file")).andExpect(status().isForbidden());
        mvc.perform(get(BACKUP + "/file").with(role("GUEST"))).andExpect(status().isForbidden());
        mvc.perform(get(BACKUP + "/file").with(role("MODERATOR")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"" + zip.getFileName() + "\""))
                .andExpect(content().string("backup"));
    }

    @Test
    void onlyModeratorsExportWorld(@TempDir Path temp) throws Exception {
        UUID id = UUID.randomUUID();
        String exports = "/api/server/exports";
        when(exportService.start(any())).thenReturn(id);
        when(exportService.getFile(id)).thenReturn(Files.writeString(temp.resolve("a.zip"), "world"));
        when(exportService.fileName()).thenReturn("world.zip");

        mvc.perform(get(exports).with(role("GUEST"))).andExpect(jsonPath("$.canDownload").value(false));
        for (String role : List.of("GUEST", "MODERATOR")) {
            boolean isAllowed = role.equals("MODERATOR");
            mvc.perform(post(exports).with(role(role))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"dimensions\":[\"minecraft:overworld\"]}"))
                    .andExpect(status().is(isAllowed ? 202 : 403));
            mvc.perform(get(exports + "/" + id + "/file").with(role(role)))
                    .andExpect(status().is(isAllowed ? 200 : 403));
        }
    }

    @Test
    void onlyAdminsRestoreAndDelete() throws Exception {
        mvc.perform(post(BACKUP + "/restore").with(role("MODERATOR"))).andExpect(status().isForbidden());
        mvc.perform(delete(BACKUP).with(role("MODERATOR"))).andExpect(status().isForbidden());
        mvc.perform(post(BACKUP + "/restore").with(role("ADMIN"))).andExpect(status().isAccepted());
        mvc.perform(delete(BACKUP).with(role("ADMIN"))).andExpect(status().isNoContent());
    }

    @Test
    void onlyAdminsManageDatapacks() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "a.zip", null, new byte[1]);
        String datapacks = "/api/server/datapacks";

        mvc.perform(get(datapacks).with(role("GUEST"))).andExpect(jsonPath("$.canManage").value(false));
        mvc.perform(multipart(datapacks).file(file).with(role("MODERATOR"))).andExpect(status().isForbidden());
        mvc.perform(delete(datapacks + "/a.zip").with(role("MODERATOR"))).andExpect(status().isForbidden());
        mvc.perform(put(datapacks + "/a.zip").with(role("MODERATOR"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}")).andExpect(status().isForbidden());

        mvc.perform(get(datapacks).with(role("ADMIN"))).andExpect(jsonPath("$.canManage").value(true));
        mvc.perform(multipart(datapacks).file(file).with(role("ADMIN"))).andExpect(status().isNoContent());
        mvc.perform(delete(datapacks + "/a.zip").with(role("ADMIN"))).andExpect(status().isNoContent());
        mvc.perform(put(datapacks + "/a.zip").with(role("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}")).andExpect(status().isNoContent());
    }

    @Test
    void onlyModeratorsDownloadDatapacks(@TempDir Path temp) throws Exception {
        Path zip = Files.writeString(temp.resolve("街.zip"), "pack");
        when(datapackService.find("街.zip")).thenReturn(zip);
        when(datapackService.find("folder")).thenReturn(temp);

        mvc.perform(get("/api/server/datapacks/{name}/file", "街.zip").with(role("GUEST"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/server/datapacks/{name}/file", "街.zip").with(role("MODERATOR")))
                .andExpect(content().string("pack"))
                .andExpect(header().string("Content-Disposition", containsString("filename*=UTF-8''%E8%A1%97.zip")));
        mvc.perform(get("/api/server/datapacks/{name}/file", "folder").with(role("MODERATOR")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("folder.zip")));
        verify(datapackService).writeZip(eq(temp), any());
    }

    @Test
    void onlyAdminsManagePlugins(@TempDir Path temp) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "a.jar", null, new byte[1]);
        String plugins = "/api/server/plugins";
        when(pluginService.overview(false, false)).thenReturn(new PluginOverview(true, false, List.of(), List.of(), false, false));
        when(pluginService.overview(true, true)).thenReturn(new PluginOverview(true, false, List.of(), List.of(), true, true));
        when(pluginService.find("a.jar")).thenReturn(Files.writeString(temp.resolve("a.jar"), "jar"));

        mvc.perform(get(plugins)).andExpect(status().is4xxClientError());
        mvc.perform(multipart(plugins).file(file)).andExpect(status().is4xxClientError());
        mvc.perform(get(plugins).with(role("GUEST"))).andExpect(jsonPath("$.canManage").value(false));
        mvc.perform(get(plugins + "/a.jar/file").with(role("GUEST"))).andExpect(status().isForbidden());
        mvc.perform(multipart(plugins).file(file).with(role("MODERATOR"))).andExpect(status().isForbidden());
        mvc.perform(delete(plugins + "/a.jar").with(role("MODERATOR"))).andExpect(status().isForbidden());
        mvc.perform(get(plugins + "/a.jar/file").with(role("MODERATOR"))).andExpect(content().string("jar"));

        mvc.perform(get(plugins).with(role("ADMIN"))).andExpect(jsonPath("$.canManage").value(true));
        mvc.perform(multipart(plugins).file(file).with(role("ADMIN"))).andExpect(status().isNoContent());
        mvc.perform(delete(plugins + "/a.jar").param("withData", "true").with(role("ADMIN"))).andExpect(status().isNoContent());
        verify(pluginService).add(any());
        verify(pluginService).delete("a.jar", true);
    }

    @Test
    void moderatorsSearchModrinthButOnlyAdminsInstall() throws Exception {
        String catalog = "/api/server/plugins/catalog";
        String install = "{\"versionIds\":[\"abc\"]}";
        when(catalogService.search("shop", 0)).thenReturn(new PluginCatalog.SearchResult("26.4", 0, 20, List.of()));

        mvc.perform(get(catalog + "/search").param("query", "shop")).andExpect(status().is4xxClientError());
        mvc.perform(post(catalog + "/install").contentType(MediaType.APPLICATION_JSON).content(install))
                .andExpect(status().is4xxClientError());
        for (String path : List.of("/search", "/projects/p/versions", "/versions/v/plan", "/updates")) {
            mvc.perform(get(catalog + path).with(role("GUEST"))).andExpect(status().isForbidden());
        }
        mvc.perform(post(catalog + "/install").with(role("MODERATOR"))
                .contentType(MediaType.APPLICATION_JSON).content(install)).andExpect(status().isForbidden());

        mvc.perform(get(catalog + "/search").param("query", "shop").with(role("MODERATOR")))
                .andExpect(jsonPath("$.gameVersion").value("26.4"));
        mvc.perform(get(catalog + "/projects/p/versions").with(role("MODERATOR"))).andExpect(status().isOk());
        mvc.perform(get(catalog + "/versions/v/plan").with(role("MODERATOR"))).andExpect(status().isOk());
        mvc.perform(get(catalog + "/updates").with(role("MODERATOR"))).andExpect(status().isOk());
        mvc.perform(post(catalog + "/install").with(role("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(install)).andExpect(status().isNoContent());
        verify(catalogService).install(List.of("abc"));
    }

    @Test
    void moderatorsCheckVersionsButOnlyAdminsSwitch() throws Exception {
        String version = "/api/server/version";
        String body = "{\"version\":\"26.3\",\"pluginVersionIds\":[\"abc\"]}";

        mvc.perform(get(version)).andExpect(status().is4xxClientError());
        mvc.perform(post(version + "/switch").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is4xxClientError());
        mvc.perform(get(version).with(role("GUEST"))).andExpect(status().isOk());
        mvc.perform(get(version + "/plan").param("version", "26.3").with(role("GUEST"))).andExpect(status().isForbidden());
        for (String role : List.of("GUEST", "MODERATOR")) {
            mvc.perform(post(version + "/switch").with(role(role)).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden());
            mvc.perform(post(version + "/rollback").with(role(role))).andExpect(status().isForbidden());
            mvc.perform(delete(version + "/jars/a.jar").with(role(role))).andExpect(status().isForbidden());
        }

        mvc.perform(get(version + "/plan").param("version", "26.3").with(role("MODERATOR"))).andExpect(status().isOk());
        mvc.perform(post(version + "/switch").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isAccepted());
        mvc.perform(post(version + "/rollback").with(role("ADMIN"))).andExpect(status().isAccepted());
        mvc.perform(delete(version + "/jars/a.jar").with(role("ADMIN"))).andExpect(status().isNoContent());
        verify(versionService).overview(false);
        verify(versionService).startSwitch("26.3", List.of("abc"));
        verify(versionService).startRollback();
        verify(versionService).deleteJar("a.jar");
    }

    @Test
    void reportsWhatTheUserCanDo() throws Exception {
        expectAbilities("GUEST", false, false);
        expectAbilities("MODERATOR", true, false);
        expectAbilities("ADMIN", true, true);
    }

    @Test
    void onlyAdminsChangeFilesInsideWorld() throws Exception {
        save("world/level.dat", "MODERATOR", 403);
        save("world/level.dat", "ADMIN", 200);
        save("server.properties", "MODERATOR", 200);
        upload("MODERATOR", 403);
        upload("ADMIN", 200);
    }

    private void expectAbilities(String role, boolean canCreate, boolean canManage) throws Exception {
        mvc.perform(get("/api/server/backups").with(role(role)))
                .andExpect(jsonPath("$.canCreate").value(canCreate))
                .andExpect(jsonPath("$.canDownload").value(canCreate))
                .andExpect(jsonPath("$.canManage").value(canManage));
    }

    private void save(String path, String role, int expected) throws Exception {
        mvc.perform(put("/api/server/files/content").param("path", path).with(role(role))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"x\"}"))
                .andExpect(status().is(expected));
    }

    private void upload(String role, int expected) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "level.dat", null, new byte[1]);
        mvc.perform(multipart("/api/server/files/upload").file(file).param("path", "world").with(role(role)))
                .andExpect(status().is(expected));
    }

    private static RequestPostProcessor role(String name) {
        return user(new SecurityUser(new User("t@example.com", "x", "tester", List.of(new Role(1L, name, name)))));
    }
}
