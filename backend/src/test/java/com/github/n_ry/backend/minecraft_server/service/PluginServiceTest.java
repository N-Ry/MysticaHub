package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.PluginOverview;
import com.github.n_ry.backend.minecraft_server.dto.PluginOverview.Plugin;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PluginServiceTest {
    @TempDir
    Path data;

    private final MinecraftServerService server = mock(MinecraftServerService.class);
    private Path plugins;
    private PluginService service;

    @BeforeEach
    void setUp() throws IOException {
        Files.writeString(data.resolve("bukkit.yml"), "");
        plugins = data.resolve("plugins");
        when(server.beginMaintenance()).thenReturn(true);
        when(server.getDetailedStatus()).thenReturn("OFFLINE");
        when(server.runningProcessId()).thenReturn(-1L);
        service = new PluginService(new WorldLocator(data.toString()),
                new WorldTaskRunner(server, mock(ApplicationEventPublisher.class)), server);
    }

    @Test
    void addsReplacesOlderVersionsAndDeletes() throws IOException {
        add("Shop-1.0.jar", plugin("name: Shop\nversion: '1.0'"));
        add("Other.jar", plugin("name: Other"));
        add("Shop-1.1.jar", plugin("name: shop\nversion: '1.1'\nauthors: [a, b]"));

        PluginOverview overview = overview();
        assertEquals(List.of("Other.jar", "Shop-1.1.jar"), files(overview));
        Plugin shop = overview.plugins().get(1);
        assertEquals("1.1", shop.version());
        assertEquals(List.of("a", "b"), shop.authors());

        // データは消す指定をしたときだけ消える
        Files.createDirectories(plugins.resolve("Other"));
        Files.writeString(Files.createDirectories(plugins.resolve("shop")).resolve("config.yml"), "x: 1");
        service.delete("Other.jar", false);
        service.delete("Shop-1.1.jar", true);

        assertEquals(List.of(), files(overview()));
        assertTrue(Files.isDirectory(plugins.resolve("Other")));
        assertFalse(Files.exists(plugins.resolve("shop")));
        assertNoLeftovers();
    }

    @Test
    void rejectsInvalidPlugins() throws IOException {
        add("Keep.jar", plugin("name: Keep"));
        byte[] valid = plugin("name: A");
        byte[] broken = Arrays.copyOf(valid, valid.length);
        broken[40] ^= 1; // 中身を壊す（CRC が合わなくなる）

        assertCode(WorldErrorCode.INVALID_PLUGIN, () -> add("a.jar", "not a jar".getBytes()));
        assertCode(WorldErrorCode.INVALID_PLUGIN, () -> add("a.jar", broken));
        assertCode(WorldErrorCode.INVALID_PLUGIN, () -> add("a.jar", jar("other.yml", "name: A")));
        assertCode(WorldErrorCode.INVALID_PLUGIN, () -> add("a.jar", plugin("version: 1")));
        assertCode(WorldErrorCode.INVALID_PLUGIN, () -> add("a.jar", plugin("name: [unclosed")));
        assertCode(WorldErrorCode.INVALID_PLUGIN, () -> add("a.jar", plugin("name: !!java.io.File /tmp")));
        for (String name : List.of("../a", "..", "a/b", "日本語")) {
            assertCode(WorldErrorCode.INVALID_PLUGIN, () -> add("a.jar", plugin("name: '" + name + "'")));
        }
        for (String file : List.of("a.zip", "../a.jar", "x/a.jar", "a%2f.jar", "x\\a.jar", "")) {
            assertCode(WorldErrorCode.INVALID_PLUGIN, () -> add(file, valid));
        }

        assertEquals(List.of("Keep.jar"), files(overview()));
        assertNoLeftovers();
    }

    @Test
    void refusesPluginsOnServersOtherThanPaper() throws IOException {
        Files.delete(data.resolve("bukkit.yml"));

        assertFalse(overview().supported());
        assertCode(WorldErrorCode.PLUGINS_UNSUPPORTED, () -> add("a.jar", plugin("name: A")));
        assertFalse(Files.exists(plugins));
    }

    @Test
    void keepsDataWhileTheServerRuns() throws IOException {
        add("a.jar", plugin("name: A"));
        Files.createDirectories(plugins.resolve("A"));
        when(server.getDetailedStatus()).thenReturn("ONLINE");

        assertCode(WorldErrorCode.PLUGIN_IN_USE, () -> service.delete("a.jar", true));
        assertTrue(Files.exists(plugins.resolve("a.jar")));
        assertTrue(Files.isDirectory(plugins.resolve("A")));
    }

    @Test
    void deletesOnlyListedPlugins() throws IOException {
        Files.createDirectories(plugins.resolve("folder.jar"));
        Files.writeString(plugins.resolve("memo.txt"), "");
        for (String file : List.of("memo.txt", "folder.jar", "..", "../bukkit.yml", "none.jar", "")) {
            assertThrows(NoSuchFileException.class, () -> service.delete(file, true));
        }
        assertTrue(Files.exists(data.resolve("bukkit.yml")));
        assertTrue(Files.exists(plugins.resolve("memo.txt")));
    }

    @Test
    void reportsChangesWaitingForRestartAndMissingDependencies() throws IOException {
        add("Base.jar", plugin("name: Base\nprovides: [Api]"));
        add("Old.jar", plugin("name: Old"));
        when(server.getDetailedStatus()).thenReturn("ONLINE");
        when(server.runningProcessId()).thenReturn(42L);

        PluginOverview started = overview();
        assertTrue(started.running());
        assertTrue(started.plugins().stream().noneMatch(Plugin::pending));

        add("New.jar", plugin("name: New\ndepend: [Base, Api, Economy]"));
        add("Paper.jar", jar("paper-plugin.yml", """
                name: Paper
                dependencies:
                  server:
                    Base: {required: true}
                    Maps: {required: false}
                    Worlds: {load: BEFORE}
                """));
        service.delete("Old.jar", false);

        PluginOverview changed = overview();
        assertEquals(List.of("Old.jar"), changed.pendingRemovals());
        assertEquals(List.of(false, true, true), changed.plugins().stream().map(Plugin::pending).toList());
        assertEquals(List.of("Economy"), changed.plugins().get(1).missingDepends());
        assertEquals(List.of("Worlds"), changed.plugins().get(2).missingDepends());

        // 起動し直すと、すべて読み込まれた状態になる
        when(server.runningProcessId()).thenReturn(43L);
        PluginOverview restarted = overview();
        assertEquals(List.of(), restarted.pendingRemovals());
        assertTrue(restarted.plugins().stream().noneMatch(Plugin::pending));
    }

    @Test
    void listsUnreadableJars() throws IOException {
        Files.createDirectories(plugins);
        Files.writeString(plugins.resolve("broken.jar"), "not a jar");

        Plugin plugin = overview().plugins().getFirst();
        assertEquals("broken.jar", plugin.file());
        assertNull(plugin.name());
    }

    private PluginOverview overview() throws IOException {
        return service.overview(true, true);
    }

    private void add(String file, byte[] content) throws IOException {
        service.add(new MockMultipartFile("file", file, null, content));
    }

    private static List<String> files(PluginOverview overview) {
        return overview.plugins().stream().map(Plugin::file).toList();
    }

    private void assertNoLeftovers() throws IOException {
        try (Stream<Path> files = Files.list(data)) {
            assertEquals(List.of("bukkit.yml", "plugins"), files.map(path -> path.getFileName().toString()).sorted().toList());
        }
    }

    private static void assertCode(WorldErrorCode code, Executable action) {
        assertEquals(code, assertThrows(WorldTaskException.class, action).getCode());
    }

    private static byte[] plugin(String yaml) throws IOException {
        return jar("plugin.yml", yaml);
    }

    private static byte[] jar(String descriptor, String yaml) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.setLevel(0);
            zip.putNextEntry(new ZipEntry(descriptor));
            zip.write(yaml.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("Main.class"));
            zip.write(new byte[64]);
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }
}
