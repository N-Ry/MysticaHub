package com.github.n_ry.backend.world_change.service;

import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskException;
import com.github.n_ry.backend.world_change.model.ChunkArea.Position;
import com.github.n_ry.backend.world_change.model.WorldChange;
import com.github.n_ry.backend.world_change.region.ChunkBlocks;
import com.github.n_ry.backend.world_change.region.RegionFile;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipFile;

/** アップロードされた内容と、書き出した時点・現在のワールドを比べる */
@Component
public class ChangeInspector {
    private final ChangeStorage storage;

    public ChangeInspector(ChangeStorage storage) {
        this.storage = storage;
    }

    /** 申請の内容を確かめ、変更の量を change に書き込む。取り込めない内容なら例外 */
    void inspect(WorldChange change, int serverVersion) throws IOException {
        int changedChunks = 0;
        int changedBlocks = 0;
        int commandBlocks = 0;
        int outsideChunks = 0;
        int missing = 0;

        try (ZipFile snapshot = new ZipFile(storage.snapshot(change.getId()).toFile())) {
            for (Position region : change.getArea().regions()) {
                RegionFile base = WorldSnapshot.region(snapshot, change, region);
                RegionFile upload = uploaded(change, "region", region);

                for (Position chunk : chunks(region)) {
                    RegionFile.Chunk before = base.get(chunk.x(), chunk.z());
                    RegionFile.Chunk after = upload.get(chunk.x(), chunk.z());

                    if (!change.getArea().contains(chunk.x(), chunk.z())) {
                        if (after != null && before != null && isDifferent(before, after)) outsideChunks++;
                        continue;
                    }

                    ChunkBlocks blocks = validate(after, chunk, serverVersion);
                    ChunkBlocks original = blocksOf(before);
                    if (blocks == null) {
                        if (original != null) missing++;
                        continue;
                    }

                    int difference = original == null ? 0 : original.countDifferences(blocks);
                    if (original == null || difference > 0) changedChunks++;
                    changedBlocks += difference;
                    commandBlocks += blocks.countCommandBlocks();
                }

                validateEntities(change, region, serverVersion);
            }
        }

        if (missing > 0) {
            throw new WorldTaskException(WorldErrorCode.MISSING_CHUNKS, missing + " チャンクがアップロードに含まれていません");
        }
        change.setChangedChunks(changedChunks);
        change.setChangedBlocks(changedBlocks);
        change.setCommandBlocks(commandBlocks);
        change.setOutsideChunks(outsideChunks);
    }

    /**
     * 書き出した後に、サーバー側でも変わったチャンク（「x z:内容の指紋」の形）。
     * current は今のワールドの地形ファイルの控え
     */
    List<String> findConflicts(WorldChange change, Path current) throws IOException {
        List<String> conflicts = new ArrayList<>();

        try (ZipFile snapshot = new ZipFile(storage.snapshot(change.getId()).toFile())) {
            for (Position region : change.getArea().regions()) {
                RegionFile base = WorldSnapshot.region(snapshot, change, region);
                RegionFile now = RegionFile.read(ChangeStorage.regionFile(current, "region", region));

                for (Position chunk : chunks(region)) {
                    if (!change.getArea().contains(chunk.x(), chunk.z())) continue;

                    ChunkBlocks currentBlocks = blocksOf(now.get(chunk.x(), chunk.z()));
                    if (currentBlocks == null) continue;

                    ChunkBlocks original = blocksOf(base.get(chunk.x(), chunk.z()));
                    if (original == null || original.countDifferences(currentBlocks) > 0) {
                        conflicts.add(chunk + ":" + Integer.toHexString(currentBlocks.fingerprint()));
                    }
                }
            }
        }
        return conflicts;
    }

    /** 取り込む対象のチャンク。手元で生成されなかった場所は、サーバーのまま残す */
    List<Position> mergeTargets(WorldChange change) throws IOException {
        List<Position> targets = new ArrayList<>();
        for (Position region : change.getArea().regions()) {
            RegionFile upload = uploaded(change, "region", region);
            for (Position chunk : chunks(region)) {
                if (change.getArea().contains(chunk.x(), chunk.z())
                        && blocksOf(upload.get(chunk.x(), chunk.z())) != null) {
                    targets.add(chunk);
                }
            }
        }
        return targets;
    }

    private RegionFile uploaded(WorldChange change, String kind, Position region) throws IOException {
        return RegionFile.read(ChangeStorage.regionFile(storage.upload(change.getId()), kind, region));
    }

    private static ChunkBlocks validate(RegionFile.Chunk chunk, Position position, int serverVersion) {
        if (chunk == null) return null;
        try {
            Map<String, Object> data = chunk.decode();
            if (!ChunkBlocks.isComplete(data)) return null;

            requireVersion(data, serverVersion);
            if (!Integer.valueOf(position.x()).equals(data.get("xPos"))
                    || !Integer.valueOf(position.z()).equals(data.get("zPos"))) {
                throw new IOException("座標が一致しません");
            }
            return ChunkBlocks.of(data);
        } catch (IOException e) {
            throw broken(position, e);
        }
    }

    private void validateEntities(WorldChange change, Position region, int serverVersion) throws IOException {
        for (String kind : List.of("entities", "poi")) {
            RegionFile file = uploaded(change, kind, region);
            for (Position chunk : chunks(region)) {
                RegionFile.Chunk data = file.get(chunk.x(), chunk.z());
                if (data == null || !change.getArea().contains(chunk.x(), chunk.z())) continue;
                try {
                    requireVersion(data.decode(), serverVersion);
                } catch (IOException e) {
                    throw broken(chunk, e);
                }
            }
        }
    }

    private static void requireVersion(Map<String, Object> data, int serverVersion) throws IOException {
        if (!(data.get("DataVersion") instanceof Integer version)) {
            throw new IOException("DataVersion がありません");
        }
        // 新しい版のチャンクをサーバーに入れると、正しく読み込めない
        if (version > serverVersion) {
            throw new WorldTaskException(WorldErrorCode.NEWER_VERSION, "サーバーより新しい版で保存されています");
        }
    }

    private static boolean isDifferent(RegionFile.Chunk a, RegionFile.Chunk b) throws IOException {
        if (Arrays.equals(a.data(), b.data())) return false;

        ChunkBlocks before = blocksOf(a);
        ChunkBlocks after = blocksOf(b);
        return before != null && after != null && before.countDifferences(after) > 0;
    }

    /** 生成が途中のチャンクは null */
    static ChunkBlocks blocksOf(RegionFile.Chunk chunk) throws IOException {
        if (chunk == null) return null;
        Map<String, Object> data = chunk.decode();
        return ChunkBlocks.isComplete(data) ? ChunkBlocks.of(data) : null;
    }

    /** 地形ファイルに入る全チャンクの座標 */
    static List<Position> chunks(Position region) {
        List<Position> chunks = new ArrayList<>(RegionFile.SIZE * RegionFile.SIZE);
        for (int z = 0; z < RegionFile.SIZE; z++) {
            for (int x = 0; x < RegionFile.SIZE; x++) {
                chunks.add(new Position(region.x() * RegionFile.SIZE + x, region.z() * RegionFile.SIZE + z));
            }
        }
        return chunks;
    }

    private static WorldTaskException broken(Position chunk, IOException cause) {
        return new WorldTaskException(WorldErrorCode.BROKEN_UPLOAD, "チャンク " + chunk + ": " + cause.getMessage());
    }
}
