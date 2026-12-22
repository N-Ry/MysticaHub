package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.dto.WorldOperation;
import com.github.n_ry.backend.minecraft_server.dto.WorldBackup;
import com.github.n_ry.backend.minecraft_server.dto.WorldBackup.Type;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import com.github.n_ry.backend.notification.model.NotificationType;
import com.github.n_ry.backend.notification.service.NotificationEvent;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.*;

class WorldBackupServiceTest {
    @TempDir
    Path temp;

    private final MinecraftServerService server = mock(MinecraftServerService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final WorldTaskRunner runner = new WorldTaskRunner(server, events);
    private Path data;
    private Path world;
    private Path backups;
    private WorldBackupService service;

    @BeforeEach
    void setUp() throws Exception {
        data = Files.createDirectories(temp.resolve("data"));
        backups = temp.resolve("backups");
        world = data.resolve("world");
        Files.writeString(data.resolve("server.properties"), "level-name=world\n");
        writeWorld("original");

        service = new WorldBackupService(runner, server, new WorldLocator(data.toString()), events, backups.toString(), 2);
        runner.stopNotice = Duration.ZERO;

        when(server.beginMaintenance()).thenReturn(true);
        when(server.getDetailedStatus()).thenReturn("OFFLINE");
        when(server.stopAndWait()).thenReturn(true);
        when(server.startProcess()).thenReturn(true);
    }

    @Test
    void backsUpAndRestoresStoppedServer() throws Exception {
        backup(Type.MANUAL);
        writeWorld("changed");
        Files.writeString(world.resolve("added.txt"), "new");

        restore(service.list().getFirst().name());

        assertNull(runner.getLastResult().error());
        assertEquals("original", region());
        assertFalse(Files.exists(world.resolve("added.txt")));
        assertFalse(Files.exists(world.resolve("session.lock")));
        assertEquals(List.of(Type.BEFORE_RESTORE, Type.MANUAL), types());
        assertNoLeftovers();
        verify(server, never()).startProcess();
        verify(server, never()).pauseSaving();
    }

    @Test
    void recordsMinecraftVersionOfEachBackup() throws Exception {
        backup(Type.MANUAL); // level.dat が読めないワールド
        Files.write(world.resolve("level.dat"), levelDat(4790, "26.1.2"));
        backup(Type.MANUAL);

        List<WorldBackup> list = service.list();
        assertEquals("26.1.2", list.get(0).minecraftVersion());
        assertEquals(4790, list.get(0).dataVersion());
        assertNull(list.get(1).minecraftVersion());
        assertNull(list.get(1).dataVersion());
    }

    @Test
    void leavesDatapacksOutOfBackupAndRestore() throws Exception {
        Path pack = Files.createDirectories(world.resolve("datapacks")).resolve("a.zip");
        Files.writeString(pack, "old");
        DatapackServiceTest.writeLevel(world, List.of("vanilla", "file/a.zip"), List.of());
        backup(Type.MANUAL);
        Path file = backups.resolve(service.list().getFirst().name());
        try (ZipFile zip = new ZipFile(file.toFile())) {
            assertTrue(zip.stream().noneMatch(entry -> entry.getName().startsWith("datapacks")));
        }

        Files.writeString(pack, "new");
        DatapackServiceTest.writeLevel(world, List.of(), List.of("vanilla", "file/a.zip"));
        restore(file.getFileName().toString());

        assertNull(runner.getLastResult().error());
        assertEquals("new", Files.readString(pack));
        // データパックの設定だけを引き継ぎ、最初から入っているものはバックアップの状態に戻す
        assertEquals(new DatapackSettings(List.of("vanilla"), List.of("file/a.zip")), DatapackSettings.read(world));
    }

    @Test
    void pausesSavingWhileCopyingRunningServer() throws Exception {
        when(server.getDetailedStatus()).thenReturn("ONLINE");

        backup(Type.MANUAL);

        InOrder order = inOrder(server);
        order.verify(server).pauseSaving();
        order.verify(server).resumeSaving();
        order.verify(server).endMaintenance();
    }

    @Test
    void resumesSavingAndPublishesNothingWhenSaveFails() throws Exception {
        when(server.getDetailedStatus()).thenReturn("ONLINE");
        doThrow(new IOException("timeout")).when(server).pauseSaving();

        backup(Type.MANUAL);

        assertEquals(WorldErrorCode.FAILED, runner.getLastResult().error());
        assertTrue(service.list().isEmpty());
        verify(server).resumeSaving();
        verify(server).endMaintenance();
    }

    @Test
    void restoresRunningServerAndStartsItAgain() throws Exception {
        backup(Type.MANUAL);
        writeWorld("changed");
        runningUntilStopped();

        restore(service.list().getFirst().name());

        assertEquals("original", region());
        InOrder order = inOrder(server);
        order.verify(server).sendCommand(startsWith("say "));
        order.verify(server).stopAndWait();
        order.verify(server).startProcess();
    }

    @Test
    void leavesWorldUntouchedWhenServerDoesNotStop() throws Exception {
        backup(Type.MANUAL);
        writeWorld("changed");
        when(server.getDetailedStatus()).thenReturn("ONLINE");
        when(server.stopAndWait()).thenReturn(false);

        restore(service.list().getFirst().name());

        assertEquals(WorldErrorCode.STOP_TIMEOUT, runner.getLastResult().error());
        assertEquals("changed", region());
        assertNoLeftovers();
        verify(server, never()).startProcess();
    }

    @Test
    void doesNotStopServerForBrokenBackup() throws Exception {
        backup(Type.MANUAL);
        Path file = backups.resolve(service.list().getFirst().name());
        byte[] bytes = Files.readAllBytes(file);
        Files.write(file, java.util.Arrays.copyOf(bytes, bytes.length / 2));
        when(server.getDetailedStatus()).thenReturn("ONLINE");

        restore(file.getFileName().toString());

        assertEquals(WorldErrorCode.BROKEN_BACKUP, runner.getLastResult().error());
        assertEquals("original", region());
        verify(server, never()).stopAndWait();
    }

    @Test
    void startsServerAgainWhenSafetyBackupFails() throws Exception {
        backup(Type.MANUAL);
        Files.delete(world.resolve("level.dat"));
        runningUntilStopped();

        restore(service.list().getFirst().name());

        assertEquals(WorldErrorCode.WORLD_NOT_FOUND, runner.getLastResult().error());
        assertEquals("original", region());
        verify(server).startProcess();
    }

    @Test
    void keepsOnlyNewestAutomaticBackups() throws Exception {
        backup(Type.MANUAL);
        for (int i = 0; i < 4; i++) backup(Type.AUTO);

        assertEquals(List.of(Type.AUTO, Type.AUTO, Type.MANUAL), types());
    }

    @Test
    void skipsScheduledBackupWhenNothingChanged() throws Exception {
        service.scheduledBackup();
        await();
        service.scheduledBackup();
        await();

        assertEquals(List.of(Type.AUTO), types());
    }

    @Test
    void notifiesFailedAutomaticBackupOnly() throws Exception {
        when(server.getDetailedStatus()).thenReturn("ONLINE");
        doThrow(new IOException("timeout")).when(server).pauseSaving();
        backup(Type.MANUAL);
        verifyNoInteractions(events);

        service.scheduledBackup();
        await();
        when(server.beginMaintenance()).thenReturn(false);
        service.scheduledBackup();

        verify(events).publishEvent(NotificationEvent.ofServer(NotificationType.BACKUP_FAILED, WorldErrorCode.FAILED));
        verify(events).publishEvent(NotificationEvent.ofServer(NotificationType.BACKUP_FAILED, WorldErrorCode.BUSY));
    }

    @Test
    void notifiesFailedRestoreAndRestart() throws Exception {
        backup(Type.MANUAL);
        Files.delete(world.resolve("level.dat"));
        runningUntilStopped();
        when(server.startProcess()).thenReturn(false);

        restore(service.list().getFirst().name());

        verify(events).publishEvent(NotificationEvent.ofServer(NotificationType.SERVER_RESTART_FAILED, null));
        verify(events, timeout(1000)).publishEvent(
                NotificationEvent.ofServer(NotificationType.RESTORE_FAILED, WorldErrorCode.WORLD_NOT_FOUND));
    }

    @Test
    void rejectsWhileBusyOrStarting() {
        when(server.getDetailedStatus()).thenReturn("STARTING");
        assertThrows(WorldTaskException.class, () -> service.startBackup(Type.MANUAL));
        verify(server).endMaintenance();

        when(server.beginMaintenance()).thenReturn(false);
        assertThrows(WorldTaskException.class, () -> service.startBackup(Type.MANUAL));
    }

    @Test
    void rejectsNamesOutsideBackupList() throws Exception {
        Files.createDirectories(backups);
        for (String name : List.of("../data/server.properties", "MANUAL.part", "20260101T000000000Z_MANUAL.zip")) {
            assertThrows(NoSuchFileException.class, () -> service.getFile(name));
            assertThrows(NoSuchFileException.class, () -> service.startRestore(name));
            assertThrows(NoSuchFileException.class, () -> service.delete(name));
        }
    }

    @Test
    void recoversWorldAfterInterruptedSwap() throws Exception {
        Files.move(world, data.resolve(".restore-old"));

        service.recoverInterruptedRestore();

        assertEquals("original", region());
    }

    private void runningUntilStopped() throws Exception {
        when(server.getDetailedStatus()).thenReturn("ONLINE");
        when(server.stopAndWait()).thenAnswer(call -> {
            when(server.getDetailedStatus()).thenReturn("OFFLINE");
            return true;
        });
    }

    private void backup(Type type) throws Exception {
        service.startBackup(type);
        await();
    }

    private void restore(String name) throws Exception {
        service.startRestore(name);
        await();
    }

    private void await() throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (runner.getOperation() != WorldOperation.NONE) {
            assertTrue(System.nanoTime() < deadline, "処理が終わりません");
            Thread.sleep(5);
        }
        Thread.sleep(20); // endMaintenance まで待つ
    }

    private static byte[] levelDat(int dataVersion, String name) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
            out.writeByte(10);
            out.writeUTF("");
            out.writeByte(10);
            out.writeUTF("Data");
            out.writeByte(3);
            out.writeUTF("DataVersion");
            out.writeInt(dataVersion);
            out.writeByte(10);
            out.writeUTF("Version");
            out.writeByte(8);
            out.writeUTF("Name");
            out.writeUTF(name);
            out.write(new byte[3]);
        }
        return bytes.toByteArray();
    }

    private void writeWorld(String content) throws IOException {
        Path region = Files.createDirectories(world.resolve("dimensions/minecraft/overworld/region"));
        Files.writeString(region.resolve("r.0.0.mca"), content);
        Files.writeString(world.resolve("level.dat"), content);
        Files.writeString(world.resolve("session.lock"), "");
    }

    private String region() throws IOException {
        return Files.readString(world.resolve("dimensions/minecraft/overworld/region/r.0.0.mca"));
    }

    private List<Type> types() throws IOException {
        return service.list().stream().map(WorldBackup::type).toList();
    }

    private void assertNoLeftovers() {
        assertFalse(Files.exists(data.resolve(".restore-new")));
        assertFalse(Files.exists(data.resolve(".restore-old")));
    }
}
