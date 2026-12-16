package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.DatapackOverview.Datapack;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.world_change.service.WorldSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InOrder;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.context.ApplicationEventPublisher;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class DatapackServiceTest {
    @TempDir
    Path data;

    private final MinecraftServerService server = mock(MinecraftServerService.class);
    private Path packs;
    private DatapackService service;

    @BeforeEach
    void setUp() throws IOException {
        packs = Files.createDirectories(data.resolve("world/datapacks"));
        when(server.beginMaintenance()).thenReturn(true);
        when(server.getDetailedStatus()).thenReturn("OFFLINE");
        writeLevel(data.resolve("world"), List.of("vanilla", "file/a.zip"), List.of("bundle"));
        service = new DatapackService(new WorldLocator(data.toString()), new WorldTaskRunner(server, mock(ApplicationEventPublisher.class)), server);
    }

    @Test
    void addsReplacesAndDeletes() throws IOException {
        Files.createDirectories(packs.resolve("folder/data"));
        Files.writeString(packs.resolve("folder/pack.mcmeta"), "{}");
        Files.writeString(packs.resolve("memo.txt"), "データパックではない");

        add("街.zip", zip("pack.mcmeta"));
        byte[] updated = zip("pack.mcmeta", "data/a.mcfunction");
        add("街.zip", updated);

        assertEquals(List.of("folder", "街.zip"), names());
        assertArrayEquals(updated, Files.readAllBytes(packs.resolve("街.zip")));

        // フォルダのものも、ダウンロードした ZIP をそのまま追加できる
        ByteArrayOutputStream downloaded = new ByteArrayOutputStream();
        service.writeZip(service.find("folder"), downloaded);
        add("copy.zip", downloaded.toByteArray());
        service.delete("copy.zip");

        service.delete("folder");
        service.delete("街.zip");
        assertEquals(List.of(), names());
        assertNoLeftovers();
    }

    @Test
    void rejectsInvalidPacks() throws IOException {
        assertCode(WorldErrorCode.INVALID_DATAPACK, () -> add("a.zip", "not a zip".getBytes()));
        assertCode(WorldErrorCode.INVALID_DATAPACK, () -> add("a.zip", zip("a/pack.mcmeta")));
        for (String name : List.of("a.jar", "../a.zip", "x/a.zip", "a%2f.zip", "x\\a.zip", "")) {
            assertCode(WorldErrorCode.INVALID_DATAPACK, () -> add(name, zip("pack.mcmeta")));
        }
        assertEquals(List.of(), names());
        assertNoLeftovers();
    }

    @Test
    void deletesOnlyListedPacks() throws IOException {
        Files.writeString(packs.resolve("memo.txt"), "");
        for (String name : List.of("memo.txt", "..", "../datapacks", "none.zip", "")) {
            assertThrows(NoSuchFileException.class, () -> service.delete(name));
        }
        assertTrue(Files.exists(packs.resolve("memo.txt")));
    }

    @Test
    void refusesWhileWorldIsInUse() throws IOException {
        add("a.zip", zip("pack.mcmeta"));
        when(server.beginMaintenance()).thenReturn(false);

        assertCode(WorldErrorCode.BUSY, () -> add("b.zip", zip("pack.mcmeta")));
        assertCode(WorldErrorCode.BUSY, () -> service.delete("a.zip"));
        assertEquals(List.of("a.zip"), names());
        assertNoLeftovers();
    }

    @Test
    void switchesWhileStoppedWithoutTouchingOtherData() throws IOException {
        add("a.zip", zip("pack.mcmeta"));
        add("街😀.zip", zip("pack.mcmeta"));
        Path world = data.resolve("world");

        service.setEnabled("街😀.zip", false);
        assertEquals(List.of(new Datapack("a.zip", true), new Datapack("街😀.zip", false)), service.list());
        assertEquals(List.of("bundle", "file/街😀.zip"), DatapackSettings.read(world).disabled());

        service.setEnabled("街😀.zip", true);
        assertEquals(new DatapackSettings(List.of("vanilla", "file/a.zip", "file/街😀.zip"), List.of("bundle")),
                DatapackSettings.read(world));
        assertEquals(4790, WorldSnapshot.dataVersion(world));
        assertEquals("after", WorldSnapshot.levelData(world).get("LevelName"));

        when(server.isServerRunning()).thenReturn(true); // 管理外のサーバー
        assertCode(WorldErrorCode.BUSY, () -> service.setEnabled("a.zip", false));
        when(server.getDetailedStatus()).thenReturn("STARTING");
        assertCode(WorldErrorCode.BUSY, () -> service.setEnabled("a.zip", false));
    }

    @Test
    void usesCommandsWhileRunning() throws Exception {
        Path world = data.resolve("world");
        when(server.getDetailedStatus()).thenReturn("ONLINE");
        when(server.sendCommand(anyString())).thenAnswer(call -> {
            Matcher command = Pattern.compile("datapack (enable|disable) \"file/(.+)\"").matcher(call.getArgument(0));
            if (command.matches()) {
                DatapackSettings.read(world).with(command.group(2), command.group(1).equals("enable")).write(world);
            }
            return true;
        });

        add("b.zip", zip("pack.mcmeta"));
        assertTrue(DatapackSettings.read(world).enabled().contains("file/b.zip"));
        add("b.zip", zip("pack.mcmeta", "new")); // 読み直させるため、無効にしてから有効にする
        service.setEnabled("b.zip", false);
        add("b.zip", zip("pack.mcmeta")); // 無効のものは、置き換えても無効のまま
        assertEquals(List.of(new Datapack("b.zip", false)), service.list());

        InOrder order = inOrder(server);
        order.verify(server).sendCommand("datapack enable \"file/b.zip\"");
        order.verify(server).sendCommand("datapack disable \"file/b.zip\"");
        order.verify(server).sendCommand("datapack enable \"file/b.zip\"");
        order.verify(server).sendCommand("datapack disable \"file/b.zip\"");
        order.verify(server, never()).sendCommand("datapack enable \"file/b.zip\"");

        // サーバーが切り替えを断ったときは、成功したことにしない
        when(server.sendCommand(anyString())).thenReturn(true);
        assertCode(WorldErrorCode.DATAPACK_NOT_SWITCHED, () -> service.setEnabled("b.zip", true));
        service.delete("b.zip");
        assertEquals(List.of(), names());
    }

    @Test
    void enablesPackAddedAgainAfterDelete() throws IOException {
        add("a.zip", zip("pack.mcmeta"));
        service.setEnabled("a.zip", false);
        service.delete("a.zip");
        add("a.zip", zip("pack.mcmeta"));
        assertEquals(List.of(new Datapack("a.zip", true)), service.list());
    }

    @Test
    void addsSettingsWhenMissing() throws IOException {
        Path world = data.resolve("world");
        writeLevel(world, null, null);
        assertEquals(new DatapackSettings(List.of(), List.of()), DatapackSettings.read(world));

        new DatapackSettings(List.of("vanilla"), List.of("file/a.zip")).write(world);

        assertFalse(DatapackSettings.read(world).isEnabled("a.zip"));
        assertEquals("after", WorldSnapshot.levelData(world).get("LevelName"));
    }

    /** @param enabled null なら、DataPacks の無い level.dat にする */
    static void writeLevel(Path world, List<String> enabled, List<String> disabled) throws IOException {
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(
                Files.newOutputStream(world.resolve("level.dat"))))) {
            out.writeByte(10);
            out.writeUTF("");
            out.writeByte(10);
            out.writeUTF("Data");
            out.writeByte(3);
            out.writeUTF("DataVersion");
            out.writeInt(4790);
            out.writeByte(11);
            out.writeUTF("Array");
            out.writeInt(2);
            out.writeLong(1);
            if (enabled != null) {
                out.writeByte(10);
                out.writeUTF("DataPacks");
                for (var list : List.of(Map.entry("Disabled", disabled), Map.entry("Enabled", enabled))) {
                    out.writeByte(9);
                    out.writeUTF(list.getKey());
                    out.writeByte(list.getValue().isEmpty() ? 0 : 8);
                    out.writeInt(list.getValue().size());
                    for (String id : list.getValue()) out.writeUTF(id);
                }
                out.writeByte(0);
            }
            out.writeByte(8);
            out.writeUTF("LevelName");
            out.writeUTF("after");
            out.write(new byte[2]);
        }
    }

    private void add(String name, byte[] content) throws IOException {
        service.add(new MockMultipartFile("file", name, null, content));
    }

    private List<String> names() throws IOException {
        return service.list().stream().map(Datapack::name).toList();
    }

    private void assertNoLeftovers() throws IOException {
        try (Stream<Path> files = Files.list(data)) {
            assertEquals(List.of("world"), files.map(path -> path.getFileName().toString()).toList());
        }
    }

    private static void assertCode(WorldErrorCode code, Executable action) {
        assertEquals(code, assertThrows(WorldTaskException.class, action).getCode());
    }

    private static byte[] zip(String... names) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (String name : names) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write(1);
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }
}
