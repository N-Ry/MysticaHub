package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.PluginCatalog;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.service.ModrinthClient.Dependency;
import com.github.n_ry.backend.minecraft_server.service.ModrinthClient.Version;
import com.github.n_ry.backend.minecraft_server.service.ModrinthClient.VersionFile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ApplicationEventPublisher;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PluginCatalogServiceTest {
    private static final String GAME_VERSION = "26.4";

    @TempDir
    Path data;

    private final ModrinthClient modrinth = mock(ModrinthClient.class);
    private final MinecraftServerService server = mock(MinecraftServerService.class);
    private final MutableClock clock = new MutableClock();
    private Path plugins;
    private PluginService pluginService;
    private PluginCatalogService service;

    @BeforeEach
    void setUp() throws IOException {
        Files.writeString(data.resolve("bukkit.yml"), "");
        plugins = data.resolve("plugins");
        when(server.beginMaintenance()).thenReturn(true);
        when(server.getDetailedStatus()).thenReturn("OFFLINE");
        when(server.runningProcessId()).thenReturn(-1L);
        WorldLocator locator = new WorldLocator(data.toString());
        pluginService = new PluginService(locator, new WorldTaskRunner(server, mock(ApplicationEventPublisher.class)), server);
        // level.dat を用意せずに済むよう、サーバーの版だけ差し替える
        service = new PluginCatalogService(modrinth, pluginService, locator, clock) {
            @Override
            String serverVersion() {
                return GAME_VERSION;
            }
        };
    }

    @Test
    void searchesPaperPluginsForTheServerVersion() throws IOException {
        when(modrinth.search(anyString(), any(), anyInt(), anyInt())).thenReturn(new ModrinthClient.SearchResult(List.of(
                new ModrinthClient.Hit("p1", "shop", "Shop", "d", "me", "https://cdn.modrinth.com/i.png", 5),
                new ModrinthClient.Hit("p2", "other", "Other", "d", "me", "https://tracker.example/i.png", 1)
        ), 2));

        PluginCatalog.SearchResult result = service.search("  shop  ", 3);

        verify(modrinth).search("shop", List.of(
                List.of("project_type:plugin"),
                List.of("categories:paper", "categories:spigot", "categories:bukkit"),
                List.of("versions:" + GAME_VERSION)
        ), 3 * PluginCatalogService.PAGE_SIZE, PluginCatalogService.PAGE_SIZE);
        assertEquals(GAME_VERSION, result.gameVersion());
        // 利用者のブラウザがほかのホストへ通信しないよう、Modrinth 以外のアイコンは渡さない
        assertEquals("https://cdn.modrinth.com/i.png", result.hits().get(0).iconUrl());
        assertNull(result.hits().get(1).iconUrl());
    }

    @Test
    void listsOnlyVersionsUsableOnThisServer() throws IOException {
        when(modrinth.versions("p1", PluginCatalogService.LOADERS, GAME_VERSION)).thenReturn(List.of(
                version("v3", "p1", "Shop-3.jar", List.of("fabric"), List.of()),
                version("v2", "p1", "Shop-2.jar", List.of("paper"), List.of()),
                version("v1", "p1", "Shop-1.zip", List.of("paper"), List.of())
        ));

        assertEquals(List.of("v2"), service.versions("p1").stream().map(PluginCatalog.Version::id).toList());
    }

    @Test
    void plansRequiredDependenciesAndMarksInstalledOnes() throws IOException {
        add("Vault.jar", plugin("name: Vault"));
        when(modrinth.versionsBySha1(any())).thenReturn(Map.of());
        when(modrinth.version("t")).thenReturn(version("t", "shop", "Shop.jar", List.of("paper"), List.of(
                new Dependency("lib", null, "required"),
                new Dependency("vault", null, "required"),
                new Dependency("extra", null, "optional")
        )));
        when(modrinth.versions(eq("lib"), any(), eq(GAME_VERSION))).thenReturn(List.of(
                version("lib-beta", "lib", "Lib-2.jar", List.of("paper"), List.of(), "beta"),
                version("lib-1", "lib", "Lib-1.jar", List.of("spigot"), List.of(new Dependency("core", null, "required")))
        ));
        when(modrinth.versions(eq("vault"), any(), eq(GAME_VERSION)))
                .thenReturn(List.of(version("vault-1", "vault", "Vault-1.jar", List.of("bukkit"), List.of())));
        when(modrinth.versions(eq("core"), any(), eq(GAME_VERSION)))
                .thenReturn(List.of(version("core-1", "core", "Core.jar", List.of("fabric"), List.of())));
        when(modrinth.projects(any())).thenReturn(List.of(
                new ModrinthClient.Project("shop", "shop", "Shop", null, null),
                new ModrinthClient.Project("lib", "lib", "Lib", null, null),
                new ModrinthClient.Project("vault", "vault", "Vault", null, null),
                new ModrinthClient.Project("core", "core", "Core", null, null)
        ));

        PluginCatalog.InstallPlan plan = service.plan("t");

        assertEquals("Shop", plan.project().title());
        List<PluginCatalog.Dependency> dependencies = plan.dependencies();
        assertEquals(List.of("lib", "vault", "core"), dependencies.stream().map(d -> d.project().id()).toList());
        // 安定版を優先する
        assertEquals("lib-1", dependencies.get(0).version().id());
        assertFalse(dependencies.get(0).installed());
        // 手動で入れたものも、名前が同じなら入っているものとして扱う
        assertTrue(dependencies.get(1).installed());
        // 使えるバージョンが無い依存は、入れられないものとして示す
        assertNull(dependencies.get(2).version());
    }

    @Test
    void installsSelectedVersionsTogether() throws IOException {
        add("Shop-1.jar", plugin("name: Shop\nversion: '1'"));
        stubVersion("a", "Shop-2.jar", plugin("name: Shop\nversion: '2'"));
        stubVersion("b", "Lib.jar", plugin("name: Lib"));

        service.install(List.of("a", "b"));

        assertEquals(List.of("Lib.jar", "Shop-2.jar"), installed());
        assertNoLeftovers();
    }

    @Test
    void installsNothingWhenAnyDownloadFails() throws IOException {
        stubVersion("a", "A.jar", plugin("name: A"));
        stubVersion("b", "B.jar", plugin("name: B"));
        doThrow(new WorldTaskException(WorldErrorCode.DOWNLOAD_MISMATCH, "x"))
                .when(modrinth).download(eqFile("B.jar"), any(), anyLong());

        assertCode(WorldErrorCode.DOWNLOAD_MISMATCH, () -> service.install(List.of("a", "b")));
        assertEquals(List.of(), installed());
        assertNoLeftovers();
    }

    @Test
    void rejectsVersionsThatCannotRunHere() throws IOException {
        when(modrinth.version("fabric")).thenReturn(version("fabric", "p", "A.jar", List.of("fabric"), List.of()));
        when(modrinth.version("old")).thenReturn(new Version("old", "p", "old", "1", "release", List.of("paper"),
                List.of("1.8.9"), null, List.of(file("A.jar")), List.of()));
        when(modrinth.version("zip")).thenReturn(version("zip", "p", "A.zip", List.of("paper"), List.of()));
        stubVersion("path", "../A.jar", plugin("name: A"));
        stubVersion("broken", "A.jar", "not a jar".getBytes());

        assertCode(WorldErrorCode.NO_COMPATIBLE_VERSION, () -> service.install(List.of("fabric")));
        assertCode(WorldErrorCode.NO_COMPATIBLE_VERSION, () -> service.install(List.of("old")));
        assertCode(WorldErrorCode.NO_COMPATIBLE_VERSION, () -> service.install(List.of("zip")));
        assertCode(WorldErrorCode.NO_COMPATIBLE_VERSION, () -> service.install(List.of()));
        assertCode(WorldErrorCode.INVALID_PLUGIN, () -> service.install(List.of("path")));
        assertCode(WorldErrorCode.INVALID_PLUGIN, () -> service.install(List.of("broken")));
        assertEquals(List.of(), installed());
        assertNoLeftovers();
    }

    @Test
    void refusesToInstallOnServersOtherThanPaper() throws IOException {
        Files.delete(data.resolve("bukkit.yml"));
        assertCode(WorldErrorCode.PLUGINS_UNSUPPORTED, () -> service.install(List.of("a")));
    }

    @Test
    void findsUpdatesAndOffersOnlyStableOnesToStableVersions() throws IOException {
        byte[] stable = plugin("name: A");
        byte[] beta = plugin("name: B");
        add("A.jar", stable);
        add("B.jar", beta);
        add("Manual.jar", plugin("name: Manual"));
        Version a1 = version("a1", "pa", "A.jar", List.of("paper"), List.of());
        Version a2 = version("a2", "pa", "A-2.jar", List.of("paper"), List.of());
        Version b1 = version("b1", "pb", "B.jar", List.of("paper"), List.of(), "beta");
        when(modrinth.versionsBySha1(any())).thenReturn(Map.of(sha1(stable), a1, sha1(beta), b1));
        when(modrinth.latestVersionsBySha1(List.of(sha1(stable)), PluginCatalogService.LOADERS, GAME_VERSION, List.of("release")))
                .thenReturn(Map.of(sha1(stable), a2));
        when(modrinth.latestVersionsBySha1(List.of(sha1(beta)), PluginCatalogService.LOADERS, GAME_VERSION,
                List.of("release", "beta", "alpha"))).thenReturn(Map.of(sha1(beta), b1));
        when(modrinth.projects(any())).thenReturn(List.of(new ModrinthClient.Project("pa", "a", "A", null, null)));

        PluginCatalog.UpdateCheck check = service.updates();

        // Modrinth のものと一致しない jar は対象にしない
        assertEquals(List.of("A.jar", "B.jar"), check.plugins().stream().map(PluginCatalog.Update::file).toList());
        PluginCatalog.Update a = check.plugins().get(0);
        assertEquals("A", a.project().title());
        assertEquals("a1", a.currentVersion());
        assertEquals("a2", a.latest().id());
        assertNull(check.plugins().get(1).latest());
    }

    @Test
    void reusesUpdateResultsUntilJarsChangeOrAnHourPasses() throws IOException {
        add("A.jar", plugin("name: A"));
        when(modrinth.versionsBySha1(any())).thenReturn(Map.of());

        service.updates();
        service.updates();
        verify(modrinth, times(1)).versionsBySha1(any());

        add("B.jar", plugin("name: B"));
        service.updates();
        verify(modrinth, times(2)).versionsBySha1(any());

        clock.advance(PluginCatalogService.UPDATE_CACHE_TTL.plusSeconds(1));
        service.updates();
        verify(modrinth, times(3)).versionsBySha1(any());
    }

    /** ダウンロードの代わりに、決めた中身を書き出す */
    private void stubVersion(String id, String fileName, byte[] content) throws IOException {
        when(modrinth.version(id)).thenReturn(version(id, "project-" + id, fileName, List.of("paper"), List.of()));
        doAnswer(invocation -> {
            Files.write(invocation.getArgument(1, Path.class), content);
            return null;
        }).when(modrinth).download(eqFile(fileName), any(), anyLong());
    }

    private static VersionFile eqFile(String fileName) {
        return org.mockito.ArgumentMatchers.argThat(file -> file != null && fileName.equals(file.filename()));
    }

    private static Version version(String id, String projectId, String fileName, List<String> loaders,
                                   List<Dependency> dependencies) {
        return version(id, projectId, fileName, loaders, dependencies, "release");
    }

    private static Version version(String id, String projectId, String fileName, List<String> loaders,
                                   List<Dependency> dependencies, String type) {
        return new Version(id, projectId, id, id, type, loaders, List.of(GAME_VERSION), null,
                List.of(file(fileName)), dependencies);
    }

    private static VersionFile file(String fileName) {
        return new VersionFile("https://cdn.modrinth.com/data/x/" + fileName, fileName, true, 1024, Map.of());
    }

    private void add(String file, byte[] content) throws IOException {
        Path part = pluginService.createPart();
        try {
            Files.write(part, content);
            pluginService.addAll(Map.of(file, part));
        } finally {
            Files.deleteIfExists(part);
        }
    }

    private List<String> installed() throws IOException {
        return pluginService.jars().stream().map(path -> path.getFileName().toString()).toList();
    }

    private void assertNoLeftovers() throws IOException {
        try (Stream<Path> files = Files.list(data)) {
            assertTrue(files.noneMatch(path -> path.getFileName().toString().endsWith(".part")));
        }
    }

    private static void assertCode(WorldErrorCode code, Executable action) {
        assertEquals(code, assertThrows(WorldTaskException.class, action).getCode());
    }

    private static String sha1(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private static byte[] plugin(String yaml) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("plugin.yml"));
            zip.write(yaml.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }
}
