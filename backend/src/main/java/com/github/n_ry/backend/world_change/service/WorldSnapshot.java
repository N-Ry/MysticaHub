package com.github.n_ry.backend.world_change.service;

import com.github.n_ry.backend.minecraft_server.service.WorldTaskRunner;
import com.github.n_ry.backend.world_change.model.ChunkArea.Position;
import com.github.n_ry.backend.world_change.model.WorldChange;
import com.github.n_ry.backend.world_change.region.Nbt;
import com.github.n_ry.backend.world_change.region.RegionFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.Deflater;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** 手元で開けるワールドの書き出しと、その読み取り */
public final class WorldSnapshot {
    /** 範囲の端でも周りの地形を見ながら作業できるよう、余分に含めるチャンク数 */
    private static final int MARGIN = 8;
    private static final int MAX_LEVEL_BYTES = 64 * 1024 * 1024;

    private WorldSnapshot() {}

    /** saves フォルダに置けばそのまま開ける形にする。予約範囲の周辺以外の地形と、プレイヤーの情報は含めない */
    static void write(WorldChange change, Path world, Path target) throws IOException {
        Set<Path> regionFiles = new HashSet<>();
        Path dimension = world.resolve(change.getDimension().folder());
        for (Position region : change.getArea().expand(MARGIN).regions()) {
            for (String kind : ChangeStorage.KINDS) {
                regionFiles.add(ChangeStorage.regionFile(dimension, kind, region));
            }
        }

        List<Path> files;
        try (Stream<Path> walk = Files.walk(world)) {
            files = walk.filter(Files::isRegularFile)
                    .filter(file -> isIncluded(world, file, regionFiles))
                    .toList();
        }
        Files.createDirectories(target.getParent());
        WorldTaskRunner.requireSpace(target.getParent(), files.stream().mapToLong(file -> file.toFile().length()).sum());

        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(target))) {
            zip.setLevel(Deflater.BEST_SPEED);
            for (Path file : files) {
                String name = world.relativize(file).toString().replace('\\', '/');
                zip.putNextEntry(new ZipEntry(folder(change) + name));
                if (name.equals("level.dat")) {
                    zip.write(forBuilding(Files.readAllBytes(file)));
                } else {
                    Files.copy(file, zip);
                }
                zip.closeEntry();
            }
        }
    }

    private static boolean isIncluded(Path world, Path file, Set<Path> regionFiles) {
        String name = file.getFileName().toString();

        if (name.endsWith(".mca")) return regionFiles.contains(file);
        return !file.startsWith(world.resolve("players"))
                && !file.startsWith(world.resolve("playerdata"))
                && !name.equals("session.lock")
                && !name.equals("level.dat_old")
                && !name.endsWith(".mcc")
                && !name.endsWith(".tmp");
    }

    private static String folder(WorldChange change) {
        return "mystica-" + change.getId() + "/";
    }

    /** 書き出した時点の地形ファイル */
    static RegionFile region(ZipFile snapshot, WorldChange change, Position region) throws IOException {
        ZipEntry entry = snapshot.getEntry(
                folder(change) + change.getDimension().folder() + "/region/r." + region.x() + "." + region.z() + ".mca");
        if (entry == null) return new RegionFile();

        try (InputStream in = snapshot.getInputStream(entry)) {
            return RegionFile.parse(in.readAllBytes());
        }
    }

    /** サーバーのワールドのデータ形式の番号。Minecraft の版が上がるほど大きくなる */
    public static int dataVersionOf(Map<?, ?> levelData) throws IOException {
        if (levelData.get("DataVersion") instanceof Integer version) return version;
        throw new IOException("level.dat に DataVersion がありません");
    }

    public static int dataVersion(Path world) throws IOException {
        return dataVersionOf(levelData(world));
    }

    /** ワールド全体の設定 */
    public static Map<?, ?> levelData(Path world) throws IOException {
        return levelData(Files.readAllBytes(world.resolve("level.dat")));
    }

    public static Map<?, ?> levelData(byte[] levelDat) throws IOException {
        Map<String, Object> level = Nbt.read(gunzip(levelDat));
        return level.get("Data") instanceof Map<?, ?> data ? data : Map.of();
    }

    /** 手元でクリエイティブとコマンドを使えるようにする。level.dat はサーバーへ取り込まない */
    private static byte[] forBuilding(byte[] levelDat) throws IOException {
        byte[] nbt = gunzip(levelDat);
        patch(nbt, 1, "allowCommands", new byte[]{1});
        patch(nbt, 3, "GameType", new byte[]{0, 0, 0, 1});

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write(nbt);
        }
        return out.toByteArray();
    }

    /** 長さの変わらない値なので、NBT 全体を組み立て直さずに書き換える */
    private static void patch(byte[] nbt, int type, String name, byte[] value) {
        byte[] text = name.getBytes(StandardCharsets.US_ASCII);
        byte[] tag = new byte[3 + text.length];
        tag[0] = (byte) type;
        tag[2] = (byte) text.length;
        System.arraycopy(text, 0, tag, 3, text.length);

        for (int i = 0; i + tag.length + value.length <= nbt.length; i++) {
            if (Arrays.equals(nbt, i, i + tag.length, tag, 0, tag.length)) {
                System.arraycopy(value, 0, nbt, i + tag.length, value.length);
                return;
            }
        }
    }

    private static byte[] gunzip(byte[] bytes) throws IOException {
        try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
            byte[] content = in.readNBytes(MAX_LEVEL_BYTES);
            if (in.read() != -1) throw new IOException("level.dat が大きすぎます");
            return content;
        }
    }
}
