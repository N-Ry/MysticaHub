package com.github.n_ry.backend.world_change.service;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.service.WorldLocator;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskException;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskRunner;
import com.github.n_ry.backend.notification.model.NotificationType;
import com.github.n_ry.backend.notification.service.NotificationEvent;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.world_change.dto.CreateChangeRequest;
import com.github.n_ry.backend.world_change.model.ChunkArea.Position;
import com.github.n_ry.backend.world_change.model.WorldChange;
import com.github.n_ry.backend.world_change.model.WorldChange.Dimension;
import com.github.n_ry.backend.world_change.model.WorldChange.Status;
import com.github.n_ry.backend.world_change.region.ChunkBlocks;
import com.github.n_ry.backend.world_change.region.RegionFile;
import com.github.n_ry.backend.world_change.repository.WorldChangeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class WorldChangeServiceTest {
    private static final int VERSION = 4790;
    private static final Position REGION = new Position(0, 0);

    @TempDir
    Path temp;

    private final WorldTaskRunner runner = mock(WorldTaskRunner.class);
    private final WorldChangeRepository repository = mock(WorldChangeRepository.class);
    private final Map<Long, WorldChange> database = new LinkedHashMap<>();
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final SecurityUser author = user(1);
    private final SecurityUser reviewer = user(2);

    private Path world;
    private Path overworld;
    private ChangeStorage storage;
    private ChunkReplacer replacer;
    private WorldChangeService service;

    @BeforeEach
    void setUp() throws Exception {
        Path data = Files.createDirectories(temp.resolve("data"));
        world = Files.createDirectories(data.resolve("world"));
        overworld = world.resolve(Dimension.OVERWORLD.folder());
        Files.createDirectories(world.resolve("players"));
        Files.writeString(world.resolve("players/secret.dat"), "secret");
        writeLevelDat();

        // チャンク 0..3 が石。1 にはエンティティがある
        RegionFile region = new RegionFile();
        for (int x = 0; x < 4; x++) region.set(x, 0, chunk(x, "minecraft:stone"));
        writeRegion(overworld, "region", region);
        RegionFile entities = new RegionFile();
        entities.set(1, 0, chunk(1, "minecraft:stone"));
        writeRegion(overworld, "entities", entities);

        WorldLocator locator = new WorldLocator(data.toString());
        storage = new ChangeStorage(temp.resolve("changes").toString());
        replacer = new ChunkReplacer(locator, storage);
        service = new WorldChangeService(repository, storage, new ChangeInspector(storage), new ChangePreview(storage),
                replacer, runner, locator, mock(RoleChecker.class), events);
        stubRunner();
        stubRepository();
    }

    @Test
    void mergesOnlyReservedChunksAndReverts() throws Exception {
        long id = submitted(1, "minecraft:gold_block");
        WorldChange change = database.get(id);
        assertEquals(Status.SUBMITTED, change.getStatus());
        assertEquals(1, change.getChangedChunks());
        assertEquals(4096, change.getChangedBlocks());
        assertEquals(1, change.getOutsideChunks());
        assertEquals("", change.getConflicts());

        service.review(id, true, "ok", reviewer);
        service.startMerge(List.of(id));

        assertEquals(Status.MERGED, database.get(id).getStatus());
        assertBlocks("minecraft:stone", "minecraft:gold_block", "minecraft:stone", "minecraft:stone");
        // 手元でエンティティがいなくなっていたので、サーバーからも消える
        assertNull(RegionFile.read(ChangeStorage.regionFile(overworld, "entities", REGION)).get(1, 0));
        assertFalse(Files.exists(storage.rollback()));

        service.startRevert(id);

        assertEquals(Status.REVERTED, database.get(id).getStatus());
        assertBlocks("minecraft:stone", "minecraft:stone", "minecraft:stone", "minecraft:stone");
        assertNotNull(RegionFile.read(ChangeStorage.regionFile(overworld, "entities", REGION)).get(1, 0));
    }

    @Test
    void drawsBeforeAndAfter() throws Exception {
        long id = submitted(1, "minecraft:gold_block");
        BufferedImage before = ImageIO.read(service.getPreview(id, "before").toFile());
        BufferedImage after = ImageIO.read(service.getPreview(id, "after").toFile());
        BufferedImage changes = ImageIO.read(service.getPreview(id, "changes").toFile());

        // 範囲（チャンク 1）の周りに 2 チャンクずつ付く。左端はチャンク -1
        assertEquals(5 * 16, before.getWidth());
        int inside = 2 * 16 + 8, outside = 3 * 16 + 8, row = 2 * 16 + 8;
        assertNotEquals(before.getRGB(inside, row), after.getRGB(inside, row));
        assertNotEquals(0, changes.getRGB(inside, row));
        // 範囲外の変更は反映されないので、画像にも出さない
        assertEquals(before.getRGB(outside, row), after.getRGB(outside, row));
        assertEquals(0, changes.getRGB(outside, row));

        assertThrows(NoSuchFileException.class, () -> service.getPreview(id, "../snapshot"));
        service.cancel(id, author);
        assertThrows(NoSuchFileException.class, () -> service.getPreview(id, "before"));
    }

    @Test
    void snapshotIsReadyForBuildingWithoutPlayerData() throws Exception {
        long id = reserve(1, 1);
        service.startSnapshot(id, author);

        try (ZipFile zip = new ZipFile(service.getSnapshot(id, author).toFile())) {
            List<String> names = zip.stream().map(ZipEntry::getName).toList();
            assertTrue(names.contains("mystica-" + id + "/level.dat"));
            assertTrue(names.contains("mystica-" + id + "/dimensions/minecraft/overworld/region/r.0.0.mca"));
            assertTrue(names.stream().noneMatch(name -> name.contains("players")));
        }
        assertThrows(AccessDeniedException.class, () -> service.getSnapshot(id, reviewer));
    }

    @Test
    void recordsConflictsForReviewer() throws Exception {
        long id = reserve(1, 1);
        service.startSnapshot(id, author);
        setServerChunk(1, "minecraft:glass");
        upload(id, 1, "minecraft:gold_block");
        service.submit(id, "", author);

        assertTrue(database.get(id).getConflicts().matches("1 0:[0-9a-f]+"));

        // 承認した後に同じチャンクがさらに変わったら、もう一度見てもらう
        service.review(id, true, "", reviewer);
        setServerChunk(1, "minecraft:bookshelf");
        assertCode(WorldErrorCode.CONFLICT, () -> service.startMerge(List.of(id)));

        // 承認する人が重なりを承知していれば、そのまま反映できる
        service.review(id, true, "", reviewer);
        service.startMerge(List.of(id));
        assertBlocks("minecraft:stone", "minecraft:gold_block", "minecraft:stone", "minecraft:stone");
    }

    @Test
    void returnsToReviewWithoutStoppingWhenServerChangedAfterApproval() throws Exception {
        long id = submitted(1, "minecraft:gold_block");
        service.review(id, true, "", reviewer);
        setServerChunk(1, "minecraft:glass");

        assertCode(WorldErrorCode.CONFLICT, () -> service.startMerge(List.of(id)));

        assertEquals(Status.SUBMITTED, database.get(id).getStatus());
        verify(runner, never()).whileStopped(anyString(), any());
        assertBlocks("minecraft:stone", "minecraft:glass", "minecraft:stone", "minecraft:stone");
    }

    @Test
    void restoresEveryChangeWhenSavingFails() throws Exception {
        long first = submitted(1, "minecraft:gold_block");
        long second = submitted(3, "minecraft:glass");
        service.review(first, true, "", reviewer);
        service.review(second, true, "", reviewer);
        doThrow(new IllegalStateException("DB に接続できません")).when(repository).saveAll(any());

        assertThrows(IllegalStateException.class, () -> service.startMerge(List.of(first, second)));

        assertBlocks("minecraft:stone", "minecraft:stone", "minecraft:stone", "minecraft:stone");
        assertFalse(Files.exists(ChangeStorage.regionFile(overworld, "poi", REGION)));
        assertFalse(Files.exists(storage.rollback()));
    }

    @Test
    void recoversWhenBackendStoppedDuringMerge() throws Exception {
        long id = submitted(1, "minecraft:gold_block");
        replacer.merge(database.get(id), List.of(new Position(1, 0))); // commit の前に落ちた状態
        assertEquals("minecraft:gold_block", blockAt(1));

        replacer.recover();

        assertBlocks("minecraft:stone", "minecraft:stone", "minecraft:stone", "minecraft:stone");
    }

    @Test
    void refusesToRevertUnderLaterMerge() throws Exception {
        long first = merged(1, "minecraft:gold_block");
        long second = merged(1, "minecraft:glass");

        assertCode(WorldErrorCode.OVERLAP, () -> service.startRevert(first));

        service.startRevert(second);
        service.startRevert(first);
        assertEquals("minecraft:stone", blockAt(1));
    }

    @Test
    void closesEverythingWhenWholeWorldIsReplaced() throws Exception {
        long merged = merged(1, "minecraft:gold_block");
        long active = reserve(3, 3);

        assertEquals(List.of(active), service.closeForOverride());

        verify(repository).deleteAll(List.of(database.get(active)));
        // 元の地形が無いので、取り消すと新しいワールドに古い地形が混ざってしまう
        assertCode(WorldErrorCode.INVALID_STATE, () -> service.startRevert(merged));
    }

    @Test
    void rejectsUnusableUploads() throws Exception {
        long id = reserve(1, 1);
        service.startSnapshot(id, author);

        // 予約した範囲のチャンクが無い
        RegionFile missing = new RegionFile();
        missing.set(0, 0, chunk(0, "minecraft:stone"));
        uploadRegion(id, missing);
        assertCode(WorldErrorCode.MISSING_CHUNKS, () -> service.submit(id, "", author));

        // サーバーより新しい版
        RegionFile newer = new RegionFile();
        newer.set(1, 0, chunk(1, "minecraft:stone", VERSION + 1));
        uploadRegion(id, newer);
        assertCode(WorldErrorCode.NEWER_VERSION, () -> service.submit(id, "", author));

        // 別の場所のチャンク
        RegionFile moved = new RegionFile();
        moved.set(1, 0, chunk(2, "minecraft:stone"));
        uploadRegion(id, moved);
        assertCode(WorldErrorCode.BROKEN_UPLOAD, () -> service.submit(id, "", author));

        // 地形ファイルではない、または途中で切れている
        assertCode(WorldErrorCode.BROKEN_UPLOAD, () -> service.saveRegion(id, "region", 0, 0,
                new ByteArrayInputStream(new byte[100]), author));
        assertEquals(Status.RESERVED, database.get(id).getStatus());
    }

    @Test
    void rejectsFilesOutsideReservation() throws Exception {
        long id = reserve(1, 1);
        service.startSnapshot(id, author);

        for (String kind : List.of("region", "../region", "data")) {
            int x = kind.equals("region") ? 5 : 0;
            assertCode(WorldErrorCode.INVALID_FILE, () -> service.saveRegion(id, kind, x, 0,
                    new ByteArrayInputStream(new byte[0]), author));
        }
        assertCode(WorldErrorCode.INVALID_FILE, () -> service.addImage(id, "<script>alert(1)</script>".getBytes(), author));
    }

    @Test
    void rejectsOverlappingReservation() throws Exception {
        long id = reserve(1, 2);

        assertCode(WorldErrorCode.OVERLAP, () -> reserve(2, 3));
        reserve(3, 3);
        service.create(new CreateChangeRequest("nether", Dimension.THE_NETHER, 16, 0, 31, 15), reviewer);

        service.cancel(id, author);
        reserve(2, 2);
    }

    @Test
    void authorCannotApproveAndOthersCannotEdit() throws Exception {
        long id = submitted(1, "minecraft:gold_block");
        assertThrows(AccessDeniedException.class, () -> service.review(id, true, "", author));

        service.review(id, false, "屋根を直してください", reviewer);
        assertEquals(Status.RESERVED, database.get(id).getStatus());
        assertThrows(AccessDeniedException.class, () -> service.submit(id, "", reviewer));
        assertThrows(AccessDeniedException.class, () -> service.cancel(id, reviewer));

        service.submit(id, "直しました", author);
        assertEquals(Status.SUBMITTED, database.get(id).getStatus());
    }

    @Test
    void ignoresNaturalChanges() throws Exception {
        ChunkBlocks grass = ChunkBlocks.of(chunk(0, "minecraft:grass_block").decode());
        ChunkBlocks dirt = ChunkBlocks.of(chunk(0, "minecraft:dirt").decode());
        ChunkBlocks command = ChunkBlocks.of(chunk(0, "minecraft:chain_command_block").decode());

        ChunkBlocks vine = ChunkBlocks.of(chunk(0, "minecraft:vine").decode());
        ChunkBlocks air = ChunkBlocks.of(chunk(0, "minecraft:cave_air").decode());

        assertEquals(0, grass.countDifferences(dirt));
        assertEquals(0, vine.countDifferences(air));
        assertEquals(vine.fingerprint(), air.fingerprint());
        assertNotEquals(grass.fingerprint(), command.fingerprint());
        assertEquals(4096, grass.countDifferences(command));
        assertEquals(4096, command.countCommandBlocks());
    }

    // ===== 準備 =====

    @Test
    void notifiesEachStepToThoseConcerned() throws Exception {
        long id = merged(1, "minecraft:gold_block");
        service.startRevert(id);
        assertEquals(List.of(NotificationType.CHANGE_SUBMITTED, NotificationType.CHANGE_APPROVED,
                NotificationType.CHANGE_READY, NotificationType.CHANGE_MERGED, NotificationType.CHANGE_REVERTED), sentTypes());

        clearInvocations(events);
        long returned = submitted(2, "minecraft:gold_block");
        service.review(returned, false, "屋根を直してください", reviewer);
        verify(events).publishEvent(new NotificationEvent(
                NotificationType.CHANGE_RETURNED, 1L, returned, null, database.get(returned).getTitle(),
                2L, "user2", "屋根を直してください"));
    }

    @Test
    void notifiesAuthorsWhoseChangesDisappear() throws Exception {
        long id = reserve(0, 0);
        service.closeForOverride();
        verify(events).publishEvent(new NotificationEvent(
                NotificationType.CHANGE_WITHDRAWN, 1L, id, null, "house", null, null, null));
    }

    @Test
    void notifiesWhenApprovalIsTakenBack() throws Exception {
        long id = submitted(1, "minecraft:gold_block");
        service.review(id, true, "", reviewer);
        setServerChunk(1, "minecraft:dirt");
        clearInvocations(events);

        assertCode(WorldErrorCode.CONFLICT, () -> service.startMerge(List.of(id)));

        assertEquals(List.of(NotificationType.CHANGE_REOPENED, NotificationType.CHANGE_SUBMITTED), sentTypes());
    }

    /** これまでに発行された通知の種類 */
    private List<NotificationType> sentTypes() {
        return mockingDetails(events).getInvocations().stream()
                .map(call -> call.getArgument(0) instanceof NotificationEvent event ? event.type() : null)
                .filter(Objects::nonNull)
                .toList();
    }

    private long reserve(int fromChunk, int toChunk) {
        return service.create(
                new CreateChangeRequest("house", Dimension.OVERWORLD, toChunk * 16 + 3, 5, fromChunk * 16, 0), author);
    }

    private long submitted(int chunkX, String block) throws Exception {
        long id = reserve(chunkX, chunkX);
        service.startSnapshot(id, author);
        upload(id, chunkX, block);
        service.submit(id, "build", author);
        return id;
    }

    private long merged(int chunkX, String block) throws Exception {
        long id = submitted(chunkX, block);
        service.review(id, true, "", reviewer);
        service.startMerge(List.of(id));
        Thread.sleep(5); // 反映日時の前後が付くようにする
        return id;
    }

    /** 予約範囲のチャンクに加えて、範囲外のチャンク 2 も変更した状態を送る */
    private void upload(long id, int chunkX, String block) throws Exception {
        RegionFile region = RegionFile.read(ChangeStorage.regionFile(overworld, "region", REGION));
        region.set(2, 0, chunk(2, "minecraft:tnt"));
        region.set(chunkX, 0, chunk(chunkX, block));
        uploadRegion(id, region);
    }

    private void uploadRegion(long id, RegionFile region) throws Exception {
        Path file = temp.resolve("upload.mca");
        region.write(file);
        service.saveRegion(id, "region", 0, 0, new ByteArrayInputStream(Files.readAllBytes(file)), author);
    }

    private void setServerChunk(int x, String block) throws Exception {
        Path file = ChangeStorage.regionFile(overworld, "region", REGION);
        RegionFile region = RegionFile.read(file);
        region.set(x, 0, chunk(x, block));
        region.write(file);
    }

    private static void writeRegion(Path dimension, String kind, RegionFile region) throws IOException {
        Path file = ChangeStorage.regionFile(dimension, kind, REGION);
        Files.createDirectories(file.getParent());
        region.write(file);
    }

    private void assertBlocks(String... expected) throws Exception {
        for (int x = 0; x < expected.length; x++) assertEquals(expected[x], blockAt(x), "chunk " + x);
    }

    private String blockAt(int x) throws Exception {
        Map<String, Object> data = RegionFile.read(ChangeStorage.regionFile(overworld, "region", REGION)).get(x, 0).decode();
        Map<?, ?> section = (Map<?, ?>) ((List<?>) data.get("sections")).getFirst();
        Map<?, ?> states = (Map<?, ?>) section.get("block_states");
        return (String) ((Map<?, ?>) ((List<?>) states.get("palette")).getFirst()).get("Name");
    }

    private static void assertCode(WorldErrorCode code, Executable action) {
        assertEquals(code, assertThrows(WorldTaskException.class, action).getCode());
    }

    private static SecurityUser user(long id) {
        User user = new User(id + "@example.com", "x", "user" + id, List.of());
        ReflectionTestUtils.setField(user, "id", id);
        return new SecurityUser(user);
    }

    /** 裏で動く処理も、その場で実行して結果を確かめる */
    private void stubRunner() throws Exception {
        doAnswer(call -> run(call.getArgument(1))).when(runner).start(any(), any());
        doAnswer(call -> run(call.getArgument(0))).when(runner).whileSavingPaused(any());
        doAnswer(call -> run(call.getArgument(1))).when(runner).whileStopped(anyString(), any());
        when(runner.runExclusively(any())).thenAnswer(call ->
                ((WorldTaskRunner.ThrowingSupplier<?>) call.getArgument(0)).get());
    }

    private static Object run(WorldTaskRunner.Task task) throws Exception {
        task.run();
        return null;
    }

    private void stubRepository() {
        when(repository.save(any())).thenAnswer(call -> {
            WorldChange change = call.getArgument(0);
            if (change.getId() == null) ReflectionTestUtils.setField(change, "id", database.size() + 1L);
            database.put(change.getId(), change);
            return change;
        });
        when(repository.findById(anyLong())).thenAnswer(call -> Optional.ofNullable(database.get(call.<Long>getArgument(0))));
        when(repository.findByStatusIn(any())).thenAnswer(call -> database.values().stream()
                .filter(change -> ((Collection<?>) call.getArgument(0)).contains(change.getStatus())).toList());
        doAnswer(call -> {
            call.<WorldChange>getArgument(0).setStatus(Status.REVERTED); // 番号を再利用しないよう、行は残す
            return null;
        }).when(repository).delete(any());
    }

    // ===== NBT =====

    private static RegionFile.Chunk chunk(int x, String block) throws IOException {
        return chunk(x, block, VERSION);
    }

    private static RegionFile.Chunk chunk(int x, String block, int version) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.write(3); // 無圧縮
        DataOutputStream out = new DataOutputStream(bytes);
        tag(out, 10, "");
        tag(out, 3, "DataVersion");
        out.writeInt(version);
        tag(out, 3, "xPos");
        out.writeInt(x);
        tag(out, 3, "zPos");
        out.writeInt(0);
        tag(out, 8, "Status");
        out.writeUTF("minecraft:full");
        tag(out, 9, "sections");
        out.writeByte(10);
        out.writeInt(1);
        tag(out, 1, "Y");
        out.writeByte(0);
        tag(out, 10, "block_states");
        tag(out, 9, "palette");
        out.writeByte(10);
        out.writeInt(1);
        tag(out, 8, "Name");
        out.writeUTF(block);
        out.write(new byte[4]); // palette の要素、block_states、section、全体の終わり
        return new RegionFile.Chunk(bytes.toByteArray(), 1);
    }

    private void writeLevelDat() throws IOException {
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(world.resolve("level.dat"))))) {
            tag(out, 10, "");
            tag(out, 10, "Data");
            tag(out, 3, "DataVersion");
            out.writeInt(VERSION);
            out.write(new byte[2]);
        }
    }

    private static void tag(DataOutputStream out, int type, String name) throws IOException {
        out.writeByte(type);
        out.writeUTF(name);
    }
}
