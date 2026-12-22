package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.ServerVersionOverview;
import com.github.n_ry.backend.minecraft_server.dto.WorldBackup;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.dto.WorldOperation;
import com.github.n_ry.backend.minecraft_server.service.LeafClient.Release;
import com.github.n_ry.backend.world_override.dto.WorldVersion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ServerVersionServiceTest {
    private static final String CURRENT = "leaf-26.1.2-3.jar";
    private static final WorldVersion WORLD = new WorldVersion("26.1.2", 4790);

    @TempDir
    Path temp;

    private final MinecraftServerService server = mock(MinecraftServerService.class);
    private final LeafClient leaf = mock(LeafClient.class);
    private final PluginCatalogService catalog = mock(PluginCatalogService.class);
    private Path data;
    private Path world;
    private ServerJarStore jars;
    private PluginService plugins;
    private WorldBackupService backups;
    private WorldTaskRunner runner;
    private ServerVersionService service;

    @BeforeEach
    void setUp() throws Exception {
        data = Files.createDirectories(temp.resolve("data"));
        world = Files.createDirectories(data.resolve("world"));
        Files.writeString(data.resolve("server.properties"), "level-name=world\n");
        Files.writeString(data.resolve("bukkit.yml"), "");
        Files.writeString(world.resolve("level.dat"), "original");
        Files.write(Files.createDirectories(data.resolve("plugins")).resolve("Shop.jar"), plugin("name: Shop\nversion: '1'"));

        when(server.beginMaintenance()).thenReturn(true);
        when(server.getDetailedStatus()).thenReturn("OFFLINE");
        when(server.stopAndWait()).thenReturn(true);
        when(server.runningProcessId()).thenReturn(-1L);

        WorldLocator locator = new WorldLocator(data.toString());
        runner = new WorldTaskRunner(server, mock(ApplicationEventPublisher.class));
        runner.stopNotice = Duration.ZERO;
        jars = new ServerJarStore(temp.resolve("servers").toString(), "", JsonMapper.builder().build());
        Files.write(Files.createDirectories(jars.dir()).resolve(CURRENT), serverJar("26.1.2", 4790, 25));
        jars.setCurrent(CURRENT);
        plugins = new PluginService(locator, runner, server);
        backups = new WorldBackupService(runner, server, locator, mock(ApplicationEventPublisher.class),
                temp.resolve("backups").toString(), 2);
        // level.dat を本物の形式で用意せずに済むよう、ワールドの版だけ差し替える
        service = new ServerVersionService(leaf, jars, runner, server, backups, plugins, catalog, locator) {
            @Override
            WorldVersion worldVersion() {
                return WORLD;
            }
        };

        when(leaf.releases()).thenReturn(List.of(
                release("26.3", 41, "a".repeat(64)),
                release("26.1.2", 3, ServerJarStore.sha256(jars.dir().resolve(CURRENT))),
                release("1.21.11", 187, "b".repeat(64))));
        for (Release release : leaf.releases()) {
            when(leaf.find(release.minecraftVersion())).thenReturn(release);
        }
    }

    @Test
    void switchesWithPluginUpdatesAndRollsBackTogether() throws Exception {
        stubDownload(serverJar("26.3", 5023, 25));
        when(catalog.stage(List.of("shop-2"), "26.3")).thenAnswer(invocation -> {
            Path part = plugins.createPart();
            Files.write(part, plugin("name: Shop\nversion: '2'"));
            return Map.of("Shop-2.jar", part);
        });

        service.startSwitch("26.3", List.of("shop-2"));
        await();

        assertNull(runner.getLastResult().error());
        assertEquals("leaf-26.3-41.jar", jars.currentName());
        assertEquals(List.of("Shop-2.jar"), pluginFiles());
        String backup = backups.list().getFirst().name();
        assertEquals(WorldBackup.Type.BEFORE_VERSION_CHANGE, backups.list().getFirst().type());
        ServerVersionOverview.LastSwitch last = service.overview(true).lastSwitch();
        assertEquals("26.1.2", last.fromVersion());
        assertEquals("26.3", last.toVersion());
        assertEquals(backup, last.backup());

        // 新しいバージョンで起動して、ワールドが変換されたことにする
        Files.writeString(world.resolve("level.dat"), "converted");
        service.startRollback();
        await();

        assertNull(runner.getLastResult().error());
        assertEquals(CURRENT, jars.currentName());
        assertEquals(List.of("Shop.jar"), pluginFiles());
        assertEquals("original", Files.readString(world.resolve("level.dat")));
        assertNull(service.overview(true).lastSwitch());
        assertNoLeftovers();
    }

    @Test
    void refusesWhileRunningAndToOlderVersions() throws IOException {
        assertCode(WorldErrorCode.DOWNGRADE_NOT_ALLOWED, () -> service.startSwitch("1.21.11", List.of()));
        // 今と同じ jar には切り替えない
        assertCode(WorldErrorCode.DOWNGRADE_NOT_ALLOWED, () -> service.startSwitch("26.1.2", List.of()));

        when(server.getDetailedStatus()).thenReturn("ONLINE");
        assertCode(WorldErrorCode.SERVER_NOT_STOPPED, () -> service.startSwitch("26.3", List.of()));
        assertCode(WorldErrorCode.SERVER_NOT_STOPPED, service::startRollback);

        when(server.getDetailedStatus()).thenReturn("OFFLINE");
        when(server.isServerRunning()).thenReturn(true);
        assertCode(WorldErrorCode.SERVER_NOT_STOPPED, () -> service.startSwitch("26.3", List.of()));
        verify(leaf, never()).download(any(), any(), anyLong());
    }

    @Test
    void keepsTheCurrentVersionWhenTheDownloadedJarCannotRunHere() throws Exception {
        expectSwitchFails(serverJar("26.3", 5023, 99), WorldErrorCode.JAVA_UNSUPPORTED);
        // ワールドより古い版のデータ形式のもの
        expectSwitchFails(serverJar("26.3", 4000, 25), WorldErrorCode.DOWNGRADE_NOT_ALLOWED);
        // 選んだものと違うバージョン、または Minecraft の本体でないもの
        expectSwitchFails(serverJar("26.2", 5023, 25), WorldErrorCode.INVALID_SERVER_JAR);
        expectSwitchFails(plugin("name: Shop"), WorldErrorCode.INVALID_SERVER_JAR);
        expectSwitchFails("not a jar".getBytes(), WorldErrorCode.INVALID_SERVER_JAR);
        assertNoLeftovers();
    }

    @Test
    void keepsTheCurrentVersionWhenPluginsCannotBeDownloaded() throws Exception {
        stubDownload(serverJar("26.3", 5023, 25));
        when(catalog.stage(any(), eq("26.3")))
                .thenThrow(new WorldTaskException(WorldErrorCode.CATALOG_UNAVAILABLE, "x"));

        service.startSwitch("26.3", List.of("shop-2"));
        await();

        assertEquals(WorldErrorCode.CATALOG_UNAVAILABLE, runner.getLastResult().error());
        assertEquals(CURRENT, jars.currentName());
        assertEquals(List.of("Shop.jar"), pluginFiles());
        assertEquals(List.of(), backups.list());
        assertNoLeftovers();
    }

    @Test
    void listsOnlyNewerReleasesAndStillWorksWithoutTheSource() throws IOException {
        ServerVersionOverview overview = service.overview(false);
        assertEquals("26.1.2", overview.current().minecraftVersion());
        assertEquals(List.of("26.3"), overview.available().stream().map(ServerVersionOverview.Release::minecraftVersion).toList());
        assertTrue(overview.stopped());

        when(leaf.releases()).thenThrow(new WorldTaskException(WorldErrorCode.VERSION_SOURCE_UNAVAILABLE, "x"));
        overview = service.overview(false);
        assertNull(overview.available());
        assertEquals(CURRENT, overview.current().file());
    }

    @Test
    void keepsJarsNeededToRunOrRollBack() throws Exception {
        stubDownload(serverJar("26.3", 5023, 25));
        service.startSwitch("26.3", List.of());
        await();
        Files.write(jars.dir().resolve("leaf-old.jar"), serverJar("26.1", 4700, 25));

        assertCode(WorldErrorCode.INVALID_STATE, () -> service.deleteJar("leaf-26.3-41.jar"));
        assertCode(WorldErrorCode.INVALID_STATE, () -> service.deleteJar(CURRENT));
        service.deleteJar("leaf-old.jar");
        assertThrows(java.nio.file.NoSuchFileException.class, () -> service.deleteJar("../data/world/level.dat"));
        assertEquals(List.of(CURRENT, "leaf-26.3-41.jar"),
                jars.jars().stream().map(path -> path.getFileName().toString()).toList());
    }

    private void expectSwitchFails(byte[] jar, WorldErrorCode code) throws Exception {
        stubDownload(jar);
        service.startSwitch("26.3", List.of());
        await();
        assertEquals(code, runner.getLastResult().error());
        assertEquals(CURRENT, jars.currentName());
        assertEquals(List.of(), backups.list());
    }

    private void stubDownload(byte[] jar) throws IOException {
        doAnswer(invocation -> {
            Files.write(invocation.getArgument(1, Path.class), jar);
            return null;
        }).when(leaf).download(any(), any(), anyLong());
    }

    private static Release release(String version, int build, String sha256) {
        return new Release(version, build, "leaf-" + version + "-" + build + ".jar", 1024, sha256,
                "https://github.com/Winds-Studio/Leaf/releases/download/ver-" + version + "/leaf.jar", Instant.EPOCH);
    }

    private List<String> pluginFiles() throws IOException {
        return plugins.jars().stream().map(path -> path.getFileName().toString()).toList();
    }

    private void assertNoLeftovers() throws IOException {
        for (Path dir : List.of(data, jars.dir())) {
            try (Stream<Path> files = Files.list(dir)) {
                assertTrue(files.noneMatch(path -> path.getFileName().toString().endsWith(".part")), dir.toString());
            }
        }
    }

    private void await() throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (runner.getOperation() != WorldOperation.NONE) {
            assertTrue(System.nanoTime() < deadline, "処理が終わりません");
            Thread.sleep(5);
        }
        Thread.sleep(20); // endMaintenance まで待つ
    }

    private static void assertCode(WorldErrorCode code, Executable action) {
        assertEquals(code, assertThrows(WorldTaskException.class, action).getCode());
    }

    static byte[] serverJar(String version, int worldVersion, int javaVersion) throws IOException {
        return zip("version.json", """
                {"id": "%s", "name": "%s", "world_version": %d, "java_version": %d, "stable": true}
                """.formatted(version, version, worldVersion, javaVersion));
    }

    private static byte[] plugin(String yaml) throws IOException {
        return zip("plugin.yml", yaml);
    }

    private static byte[] zip(String entry, String content) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(content.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }
}
