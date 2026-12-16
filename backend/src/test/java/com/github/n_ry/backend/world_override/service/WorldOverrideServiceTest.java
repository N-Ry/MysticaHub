package com.github.n_ry.backend.world_override.service;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.minecraft_server.dto.WorldBackup;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.dto.WorldOperation;
import com.github.n_ry.backend.minecraft_server.service.MinecraftServerService;
import com.github.n_ry.backend.minecraft_server.service.WorldBackupService;
import com.github.n_ry.backend.minecraft_server.service.WorldLocator;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskException;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskRunner;
import com.github.n_ry.backend.notification.model.NotificationType;
import com.github.n_ry.backend.notification.service.NotificationEvent;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.world_change.service.WorldChangeService;
import com.github.n_ry.backend.world_override.dto.CreateOverrideRequest;
import com.github.n_ry.backend.world_override.dto.OverrideOverview;
import com.github.n_ry.backend.world_override.dto.WorldVersion;
import com.github.n_ry.backend.world_override.model.WorldOverride;
import com.github.n_ry.backend.world_override.model.WorldOverride.Status;
import com.github.n_ry.backend.world_override.repository.WorldOverrideRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.util.unit.DataSize;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

class WorldOverrideServiceTest {
    private static final int VERSION = 4790;
    private static final String REGION = "dimensions/minecraft/overworld/region/r.0.0.mca";

    @TempDir
    Path temp;

    private String serverStatus = "OFFLINE";
    /** 状態だけを持つサーバー。停止と起動は必ず成功する */
    private final MinecraftServerService server = mock(MinecraftServerService.class, call ->
            switch (call.getMethod().getName()) {
                case "getDetailedStatus" -> serverStatus;
                case "stopAndWait" -> {
                    serverStatus = "OFFLINE";
                    yield true;
                }
                case "startProcess" -> {
                    serverStatus = "STARTING";
                    yield true;
                }
                case "beginMaintenance" -> true;
                default -> RETURNS_DEFAULTS.answer(call);
            });
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final WorldTaskRunner runner = new WorldTaskRunner(server, events);
    private final WorldChangeService changes = mock(WorldChangeService.class);
    private final WorldOverrideRepository repository = mock(WorldOverrideRepository.class);
    private final RoleChecker roles = mock(RoleChecker.class);
    private final Map<Long, WorldOverride> database = new LinkedHashMap<>();
    private final SecurityUser author = user(1);
    private final SecurityUser admin = user(2);

    private Path data;
    private Path world;
    private WorldBackupService backups;
    private OverrideStorage storage;
    private WorldOverrideService service;

    @BeforeEach
    void setUp() throws Exception {
        data = Files.createDirectories(temp.resolve("data"));
        world = data.resolve("world");
        write(world.resolve("level.dat"), levelDat(VERSION));
        write(world.resolve(REGION), "server".getBytes());
        write(world.resolve("only-on-server.txt"), "x".getBytes());
        write(world.resolve("players/data/steve.dat"), "server items".getBytes());

        ReflectionTestUtils.setField(runner, "stopNotice", Duration.ZERO);
        when(roles.hasRole(admin, "ADMIN")).thenReturn(true);
        stubRepository();

        WorldLocator locator = new WorldLocator(data.toString());
        backups = new WorldBackupService(runner, server, locator, events, temp.resolve("backups").toString(), 2);
        storage = new OverrideStorage(temp.resolve("changes").toString());
        service = new WorldOverrideService(repository, storage, backups, changes, runner, locator, roles,
                TransactionOperations.withoutTransaction(), events, DataSize.ofMegabytes(1));
    }

    @Test
    void replacesWorldButKeepsServerPlayers() throws Exception {
        when(changes.closeForOverride()).thenReturn(List.of(7L));
        write(world.resolve("datapacks/server.zip"), "server pack".getBytes());
        long other = submitted(zip("", VERSION), user(3));
        service.review(other, true, "", admin);
        long id = submitted(zip("My World/", VERSION), author);
        assertEquals(List.of("castle.zip", "街"), List.of(database.get(id).getDatapacks().split("\n")));
        assertEquals(1, database.get(id).getRegionFiles());

        service.review(id, true, "ok", admin);
        assertCode(WorldErrorCode.INVALID_STATE, () -> service.startApply(id, "wrong", null, admin));
        apply(id);

        assertNull(runner.getLastResult().error());
        assertEquals("proposed", Files.readString(world.resolve(REGION)));
        assertFalse(Files.exists(world.resolve("only-on-server.txt")));
        assertEquals("server items", Files.readString(world.resolve("players/data/steve.dat")));
        assertFalse(Files.exists(world.resolve("players/data/alex.dat")));
        assertFalse(Files.exists(world.resolve("session.lock")));
        // データパックは個別に管理するため、提案のものは取り込まない
        assertEquals("server pack", Files.readString(world.resolve("datapacks/server.zip")));
        assertFalse(Files.exists(world.resolve("datapacks/castle.zip")));

        WorldOverride applied = database.get(id);
        WorldBackup backup = backups.list().getFirst();
        assertEquals(Status.APPLIED, applied.getStatus());
        assertEquals(WorldBackup.Type.BEFORE_OVERRIDE, backup.type());
        assertEquals(backup.name(), applied.getBackupName());
        assertFalse(Files.exists(storage.zip(id)));
        verify(changes).deleteFiles(List.of(7L));
        // 上書きする前のワールドを見て承認されたものは、見直してもらう
        assertEquals(Status.SUBMITTED, database.get(other).getStatus());

        backups.startRestore(backup.name());
        await();
        assertEquals("server", Files.readString(world.resolve(REGION)));
        assertTrue(Files.exists(world.resolve("only-on-server.txt")));
    }

    @Test
    void keepsWorldWhenBackupFails() throws Exception {
        long id = approved();
        // バックアップの置き場がフォルダとして使えない
        Files.writeString(temp.resolve("backups"), "");

        apply(id);

        assertEquals(WorldErrorCode.FAILED, runner.getLastResult().error());
        assertUntouched(id);
    }

    @Test
    void keepsWorldWhenRecordingFails() throws Exception {
        long id = approved();
        when(changes.closeForOverride()).thenThrow(new IllegalStateException("DB に接続できません"));
        serverStatus = "ONLINE";

        apply(id);

        assertEquals(WorldErrorCode.FAILED, runner.getLastResult().error());
        assertEquals("server", Files.readString(world.resolve(REGION)));
        assertTrue(Files.exists(storage.zip(id)));
        verify(changes, never()).deleteFiles(any());
        assertEquals("STARTING", serverStatus); // 元のワールドで起動し直す
    }

    @Test
    void rejectsUnusableWorlds() throws Exception {
        assertCheckFails(WorldErrorCode.BROKEN_WORLD, "not a zip".getBytes());
        assertCheckFails(WorldErrorCode.BROKEN_WORLD, zip(Map.of("readme.txt", new byte[1])));
        assertCheckFails(WorldErrorCode.BROKEN_WORLD, zip(Map.of("level.dat", levelDat(VERSION))));
        assertCheckFails(WorldErrorCode.BROKEN_WORLD, zip(Map.of("level.dat", new byte[10], REGION, new byte[1])));
        assertCheckFails(WorldErrorCode.BROKEN_WORLD, zip(Map.of(
                "a/level.dat", levelDat(VERSION), "a/" + REGION, new byte[1],
                "b/level.dat", levelDat(VERSION), "b/" + REGION, new byte[1])));
        assertCheckFails(WorldErrorCode.BROKEN_WORLD, zip(Map.of(
                "level.dat", levelDat(VERSION), REGION, new byte[1], "data/../../../evil.txt", new byte[1])));

        // 地形の中身が 1 バイトだけ壊れている
        byte[] damaged = zip("", VERSION);
        int position = new String(damaged, java.nio.charset.StandardCharsets.ISO_8859_1).indexOf("proposed");
        damaged[position]++;
        assertCheckFails(WorldErrorCode.BROKEN_WORLD, damaged);
    }

    @Test
    void appliesDifferentVersionOnlyAfterConfirmation() throws Exception {
        for (int version : List.of(VERSION - 1, VERSION + 1)) {
            write(world.resolve("level.dat"), levelDat(VERSION));
            write(world.resolve(REGION), "server".getBytes());
            long id = submitted(zip("", version), author);
            service.review(id, true, "", admin);

            OverrideOverview overview = service.getOverview(admin);
            assertEquals(new WorldVersion("v" + VERSION, VERSION), overview.serverVersion());
            assertEquals(new WorldVersion("v" + version, version), overview.overrides().getFirst().version());

            assertCode(WorldErrorCode.VERSION_MISMATCH, () -> service.startApply(id, "world", null, admin));
            // 確認した後にサーバーの版が変わっていたら、確認し直してもらう
            assertCode(WorldErrorCode.VERSION_MISMATCH, () -> service.startApply(id, "world", VERSION + 5, admin));
            assertEquals("server", Files.readString(world.resolve(REGION)));

            service.startApply(id, "world", VERSION, admin);
            await();
            assertNull(runner.getLastResult().error());
            assertEquals("proposed", Files.readString(world.resolve(REGION)));
        }
    }

    @Test
    void acceptsOldFolderLayoutOnlyFromOlderVersions() throws Exception {
        long id = submitted(zip(Map.of("level.dat", levelDat(VERSION - 1), "region/r.0.0.mca", new byte[1])), author);
        assertEquals(1, database.get(id).getRegionFiles());

        service.cancel(id, author);
        assertCheckFails(WorldErrorCode.BROKEN_WORLD,
                zip(Map.of("level.dat", levelDat(VERSION), "region/r.0.0.mca", new byte[1])));
    }

    @Test
    void recordsWhyCheckCouldNotStart() throws Exception {
        byte[] zip = zip("", VERSION);
        long id = create(zip, author);
        upload(id, 0, zip, author);

        serverStatus = "STARTING";
        assertCode(WorldErrorCode.BUSY, () -> service.submit(id, author));
        assertEquals("BUSY", service.getOverview(author).overrides().getFirst().errorCode());

        // 同じ提案の検査をやり直して通ったら、エラーは消える
        serverStatus = "OFFLINE";
        service.submit(id, author);
        await();
        assertEquals(Status.SUBMITTED, database.get(id).getStatus());
        assertNull(database.get(id).getErrorCode());
    }

    @Test
    void recordsInterruptedCheck() throws Exception {
        long id = create(new byte[1], author);
        database.get(id).setStatus(Status.CHECKING);

        service.resetInterruptedChecks();

        assertEquals(Status.UPLOADING, database.get(id).getStatus());
        assertEquals("FAILED", database.get(id).getErrorCode());
    }

    @Test
    void allowsOneProposalPerPerson() throws Exception {
        long unfinished = create(zip("", VERSION), author);
        long id = submitted(zip("", VERSION), author);
        assertFalse(database.containsKey(unfinished)); // 送信途中のものは置き換える

        assertCode(WorldErrorCode.ALREADY_PROPOSED, () -> create(new byte[1], author));
        assertFalse(service.getOverview(author).canPropose());
        submitted(zip("", VERSION), user(3));

        service.review(id, false, "作り直してください", admin);
        assertFalse(Files.exists(storage.zip(id)));
        assertTrue(service.getOverview(author).canPropose());
        create(new byte[1], author);
        assertCode(WorldErrorCode.TOO_LARGE, () -> create(new byte[2 * 1024 * 1024], user(4)));
    }

    @Test
    void receivesPiecesAndAcceptsRetry() throws Exception {
        byte[] zip = zip("", VERSION);
        long id = create(zip, author);

        upload(id, 0, Arrays.copyOfRange(zip, 0, 60), author);
        assertCode(WorldErrorCode.BROKEN_WORLD, () -> service.submit(id, author));
        assertCode(WorldErrorCode.BROKEN_WORLD, () -> upload(id, 61, new byte[1], author)); // 間が抜けている
        upload(id, 50, Arrays.copyOfRange(zip, 50, zip.length), author);
        assertCode(WorldErrorCode.BROKEN_WORLD, () -> upload(id, zip.length, new byte[1], author)); // 申告より大きい
        assertArrayEquals(zip, Files.readAllBytes(storage.zip(id)));

        service.submit(id, author);
        await();
        assertEquals(Status.SUBMITTED, database.get(id).getStatus());
        // 検査した後は差し替えられない
        assertCode(WorldErrorCode.INVALID_STATE, () -> upload(id, 0, new byte[1], author));
    }

    @Test
    void adminMayApproveOwnProposal() throws Exception {
        long id = submitted(zip("", VERSION), admin);
        service.review(id, true, "", admin);

        assertTrue(service.getOverview(author).overrides().getFirst().selfApproved());
        assertTrue(service.getOverview(admin).overrides().getFirst().can().apply());
    }

    @Test
    void othersCannotTouchProposal() throws Exception {
        long id = submitted(zip("", VERSION), author);
        SecurityUser stranger = user(3);

        assertThrows(AccessDeniedException.class, () -> service.getZip(id, stranger));
        assertThrows(AccessDeniedException.class, () -> service.cancel(id, stranger));
        assertThrows(AccessDeniedException.class, () -> upload(id, 0, new byte[1], stranger));
        assertCode(WorldErrorCode.INVALID_STATE, () -> service.startApply(id, "world", null, admin)); // 承認前

        assertEquals(storage.zip(id), service.getZip(id, admin));
        service.cancel(id, author);
        assertFalse(Files.exists(storage.zip(id)));
    }

    @Test
    void notifiesEachStepToThoseConcerned() throws Exception {
        when(changes.closeForOverride()).thenReturn(List.of());
        long other = submitted(zip("", VERSION), user(3));
        service.review(other, true, "", admin);
        long id = approved();
        clearInvocations(events);

        apply(id);

        assertEquals(List.of(NotificationType.OVERRIDE_APPLIED, NotificationType.OVERRIDE_REOPENED,
                NotificationType.OVERRIDE_SUBMITTED), sentTypes());
    }

    @Test
    void notifiesProposerOfFailedCheckAndCancellation() throws Exception {
        assertCheckFails(WorldErrorCode.BROKEN_WORLD, "not a zip".getBytes());
        long id = submitted(zip("", VERSION), author);
        service.cancel(id, admin);

        assertEquals(List.of(NotificationType.OVERRIDE_CHECK_FAILED, NotificationType.OVERRIDE_SUBMITTED,
                NotificationType.OVERRIDE_CANCELLED), sentTypes());
    }

    /** これまでに発行された通知の種類 */
    private List<NotificationType> sentTypes() {
        return mockingDetails(events).getInvocations().stream()
                .map(call -> call.getArgument(0) instanceof NotificationEvent event ? event.type() : null)
                .filter(Objects::nonNull)
                .toList();
    }

    // ===== 準備 =====

    private long create(byte[] zip, SecurityUser user) throws IOException {
        return service.create(new CreateOverrideRequest("new world", "", zip.length), user);
    }

    private void upload(long id, long offset, byte[] part, SecurityUser user) throws IOException {
        service.upload(id, offset, new ByteArrayInputStream(part), user);
    }

    private long submitted(byte[] zip, SecurityUser user) throws Exception {
        long id = create(zip, user);
        upload(id, 0, zip, user);
        service.submit(id, user);
        await();
        assertNull(runner.getLastResult().error());
        assertEquals(Status.SUBMITTED, database.get(id).getStatus());
        return id;
    }

    private long approved() throws Exception {
        long id = submitted(zip("", VERSION), author);
        service.review(id, true, "", admin);
        return id;
    }

    private void apply(long id) throws Exception {
        service.startApply(id, "world", null, admin);
        await();
    }

    private void assertCheckFails(WorldErrorCode code, byte[] zip) throws Exception {
        long id = create(zip, author);
        upload(id, 0, zip, author);
        service.submit(id, author);
        await();

        assertEquals(code, runner.getLastResult().error());
        WorldOverride failed = database.get(id);
        assertEquals(Status.UPLOADING, failed.getStatus());
        assertEquals(code.name(), failed.getErrorCode());
        assertNotNull(failed.getErrorDetail());
    }

    private void assertUntouched(long id) throws IOException {
        assertEquals("server", Files.readString(world.resolve(REGION)));
        assertEquals(Status.APPROVED, database.get(id).getStatus());
        assertTrue(Files.exists(storage.zip(id)));
        assertFalse(Files.exists(data.resolve(".restore-new")));
        assertFalse(Files.exists(data.resolve(".restore-old")));
        verify(changes, never()).closeForOverride();
    }

    private void await() throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (runner.getOperation() != WorldOperation.NONE) {
            assertTrue(System.nanoTime() < deadline, "処理が終わりません");
            Thread.sleep(5);
        }
    }

    private static void assertCode(WorldErrorCode code, Executable action) {
        assertEquals(code, assertThrows(WorldTaskException.class, action).getCode());
    }

    private static SecurityUser user(long id) {
        User user = new User(id + "@example.com", "x", "user" + id, List.of());
        ReflectionTestUtils.setField(user, "id", id);
        return new SecurityUser(user);
    }

    private void stubRepository() {
        long[] sequence = {0};
        when(repository.save(any())).thenAnswer(call -> {
            WorldOverride override = call.getArgument(0);
            if (override.getId() == null) ReflectionTestUtils.setField(override, "id", ++sequence[0]);
            database.put(override.getId(), override);
            return override;
        });
        when(repository.findById(anyLong())).thenAnswer(call -> Optional.ofNullable(database.get(call.<Long>getArgument(0))));
        when(repository.findAllByOrderByIdDesc()).thenAnswer(call -> database.values().stream()
                .sorted((a, b) -> Long.compare(b.getId(), a.getId())).toList());
        when(repository.findByStatusIn(any())).thenAnswer(call -> database.values().stream()
                .filter(override -> call.<Collection<?>>getArgument(0).contains(override.getStatus())).toList());
        doAnswer(call -> database.remove(call.<WorldOverride>getArgument(0).getId())).when(repository).delete(any());
    }

    private static void write(Path file, byte[] content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, content);
    }

    /** @param folder ワールドをフォルダごと圧縮した場合の、フォルダの名前 */
    private static byte[] zip(String folder, int version) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put(folder + "level.dat", levelDat(version));
        files.put(folder + REGION, "proposed".getBytes());
        files.put(folder + "players/data/alex.dat", "local items".getBytes());
        files.put(folder + "session.lock", new byte[0]);
        files.put(folder + "datapacks/castle.zip", new byte[1]);
        files.put(folder + "datapacks/街/pack.mcmeta", new byte[1]);
        return zip(files);
    }

    private static byte[] zip(Map<String, byte[]> files) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.setLevel(0); // 中身の位置を探せるようにする
            for (Map.Entry<String, byte[]> file : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue());
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private static byte[] levelDat(int version) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
            out.writeByte(10);
            out.writeUTF("");
            out.writeByte(10);
            out.writeUTF("Data");
            out.writeByte(3);
            out.writeUTF("DataVersion");
            out.writeInt(version);
            out.writeByte(10);
            out.writeUTF("Version");
            out.writeByte(8);
            out.writeUTF("Name");
            out.writeUTF("v" + version);
            out.write(new byte[3]);
        }
        return bytes.toByteArray();
    }
}
