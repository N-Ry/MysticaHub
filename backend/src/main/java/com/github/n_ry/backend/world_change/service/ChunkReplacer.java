package com.github.n_ry.backend.world_change.service;

import com.github.n_ry.backend.minecraft_server.service.WorldLocator;
import com.github.n_ry.backend.world_change.model.ChunkArea.Position;
import com.github.n_ry.backend.world_change.model.WorldChange;
import com.github.n_ry.backend.world_change.region.RegionFile;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 停止中のワールドのチャンクを差し替える。
 * 書き換える前のファイルを控えておき、commit するまでは rollback で全部を元に戻せる。
 */
@Component
public class ChunkReplacer {
    private static final Logger LOGGER = LoggerFactory.getLogger(ChunkReplacer.class);
    private static final String ABSENT_SUFFIX = ".absent";
    private static final String PARTIAL_SUFFIX = ".tmp";
    private static final String CHUNK_LIST = "chunks.txt";

    private final WorldLocator worldLocator;
    private final ChangeStorage storage;

    public ChunkReplacer(WorldLocator worldLocator, ChangeStorage storage) {
        this.worldLocator = worldLocator;
        this.storage = storage;
    }

    /** 前回の差し替えが途中で落ちていた場合に、元へ戻す */
    @PostConstruct
    void recover() {
        try {
            if (Files.exists(storage.rollback())) {
                rollback();
                LOGGER.warn("中断された反映を取り消し、元のワールドに戻しました");
            }
        } catch (IOException e) {
            LOGGER.error("中断された反映を元に戻せませんでした", e);
        }
    }

    /** アップロードされたチャンクを取り込む。取り込む前の状態は before に残す */
    void merge(WorldChange change, List<Position> chunks) throws IOException {
        Path before = storage.before(change.getId());
        FileSystemUtils.deleteRecursively(before);
        Files.createDirectories(before);
        Files.write(before.resolve(CHUNK_LIST), chunks.stream().map(Position::toString).toList());

        replace(change, chunks, storage.upload(change.getId()), before);
    }

    /** 取り込む前の状態に戻す */
    void revert(WorldChange change) throws IOException {
        Path before = storage.before(change.getId());
        List<Position> chunks = Files.readAllLines(before.resolve(CHUNK_LIST)).stream().map(Position::parse).toList();

        replace(change, chunks, before, null);
    }

    void commit() throws IOException {
        Path rollback = storage.rollback();
        if (!Files.exists(rollback)) return;

        // 途中まで消えた控えで復旧しないよう、名前を変えてから消す
        Path done = rollback.resolveSibling("rollback-done");
        FileSystemUtils.deleteRecursively(done);
        Files.move(rollback, done);
        FileSystemUtils.deleteRecursively(done);
    }

    void rollback() throws IOException {
        Path rollback = storage.rollback();
        if (!Files.exists(rollback)) return;
        Path world = worldLocator.worldDir();

        List<Path> files;
        try (Stream<Path> walk = Files.walk(rollback)) {
            files = walk.filter(Files::isRegularFile)
                    .filter(file -> !file.toString().endsWith(PARTIAL_SUFFIX))
                    .toList();
        }
        for (Path file : files) {
            String name = rollback.relativize(file).toString();
            if (name.endsWith(ABSENT_SUFFIX)) {
                Files.deleteIfExists(world.resolve(name.substring(0, name.length() - ABSENT_SUFFIX.length())));
            } else {
                Files.copy(file, world.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        commit();
    }

    private void replace(WorldChange change, List<Position> chunks, Path source, Path before) throws IOException {
        Path dimension = worldLocator.worldDir().resolve(change.getDimension().folder());
        Map<Position, List<Position>> byRegion = chunks.stream().collect(Collectors.groupingBy(chunk -> new Position(
                Math.floorDiv(chunk.x(), RegionFile.SIZE),
                Math.floorDiv(chunk.z(), RegionFile.SIZE)
        )));

        for (Map.Entry<Position, List<Position>> entry : byRegion.entrySet()) {
            for (String kind : ChangeStorage.KINDS) {
                Path target = ChangeStorage.regionFile(dimension, kind, entry.getKey());
                RegionFile current = RegionFile.read(target);
                RegionFile incoming = RegionFile.read(ChangeStorage.regionFile(source, kind, entry.getKey()));
                RegionFile previous = new RegionFile();

                for (Position chunk : entry.getValue()) {
                    previous.set(chunk.x(), chunk.z(), current.get(chunk.x(), chunk.z()));
                    // エンティティなどが無いチャンクはファイルにも無い。その場合はサーバー側からも取り除く
                    current.set(chunk.x(), chunk.z(), incoming.get(chunk.x(), chunk.z()));
                }

                if (before != null) write(previous, ChangeStorage.regionFile(before, kind, entry.getKey()));
                keepOriginal(target);
                write(current, target);
            }
        }
    }

    private void keepOriginal(Path target) throws IOException {
        Path copy = storage.rollback().resolve(worldLocator.worldDir().relativize(target).toString());
        Path absent = copy.resolveSibling(copy.getFileName() + ABSENT_SUFFIX);
        // 複数の申請が同じファイルに触れる場合は、最初の控えを残す
        if (Files.exists(copy) || Files.exists(absent)) return;

        Files.createDirectories(copy.getParent());
        if (!Files.exists(target)) {
            Files.createFile(absent);
            return;
        }
        Path partial = copy.resolveSibling(copy.getFileName() + PARTIAL_SUFFIX);
        Files.copy(target, partial, StandardCopyOption.REPLACE_EXISTING);
        Files.move(partial, copy, StandardCopyOption.ATOMIC_MOVE);
    }

    private static void write(RegionFile region, Path target) throws IOException {
        Files.createDirectories(target.getParent());
        Path partial = target.resolveSibling(target.getFileName() + PARTIAL_SUFFIX);
        region.write(partial);
        Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
