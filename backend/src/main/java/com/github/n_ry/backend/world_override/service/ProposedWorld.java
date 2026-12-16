package com.github.n_ry.backend.world_override.service;

import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.service.WorldArchive;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskException;
import com.github.n_ry.backend.world_change.service.WorldSnapshot;
import com.github.n_ry.backend.world_override.dto.WorldVersion;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/** 提案された ZIP の中のワールド。フォルダごと圧縮していても、中身だけを圧縮していても読める */
final class ProposedWorld implements AutoCloseable {
    /** 個別に管理するため、提案からは取り込まない */
    private static final String DATAPACKS = "datapacks";
    /** 持ち物・位置・実績。サーバー側のものを残すため、提案からは取り込まない（players 以外は古い版の名前） */
    private static final Set<String> PLAYER_DIRS = Set.of("players", "playerdata", "advancements", "stats");
    private static final String OVERWORLD = "dimensions/minecraft/overworld/region/";
    private static final String OLD_OVERWORLD = "region/";
    private static final String LEVEL_DAT = "level.dat";

    private final ZipFile zip;
    private final String folder;
    private final Map<?, ?> level;

    private ProposedWorld(ZipFile zip) throws IOException {
        this.zip = zip;
        this.folder = findFolder(zip);

        ZipEntry levelDat = zip.stream()
                .filter(entry -> LEVEL_DAT.equals(relative(entry.getName())))
                .findFirst().orElseThrow();
        try (InputStream in = zip.getInputStream(levelDat)) {
            this.level = WorldSnapshot.levelData(in.readNBytes(16 * 1024 * 1024));
        }
    }

    interface Action {
        void run(ProposedWorld world) throws IOException;
    }

    /** 読み取れない内容は、提案した人が直せるように BROKEN_WORLD として扱う */
    static void read(Path file, Action action) throws IOException {
        try (ProposedWorld world = open(file)) {
            action.run(world);
        } catch (ZipException e) {
            throw broken(e.getMessage());
        }
    }

    private static ProposedWorld open(Path file) throws IOException {
        ZipFile zip = WorldArchive.open(file);
        try {
            return new ProposedWorld(zip);
        } catch (WorldTaskException e) {
            zip.close();
            throw e;
        } catch (IOException | RuntimeException e) {
            zip.close();
            throw broken("level.dat を読み込めません: " + e.getMessage());
        }
    }

    /** 一番浅い場所にある level.dat のフォルダを、ワールドとみなす */
    private static String findFolder(ZipFile zip) {
        List<String> folders = zip.stream()
                .map(entry -> slashes(entry.getName()))
                .filter(name -> name.equals(LEVEL_DAT) || name.endsWith("/" + LEVEL_DAT))
                .map(name -> name.substring(0, name.length() - LEVEL_DAT.length()))
                .sorted(Comparator.comparingLong(ProposedWorld::depth))
                .toList();

        if (folders.isEmpty()) throw broken("level.dat がありません");
        if (folders.size() > 1 && depth(folders.get(0)) == depth(folders.get(1))) {
            throw broken("ワールドが複数入っています");
        }
        return folders.getFirst();
    }

    private static long depth(String folder) {
        return folder.chars().filter(c -> c == '/').count();
    }

    /** ワールドのフォルダから見たパス。取り込まないものは null */
    private String relative(String entryName) {
        String name = slashes(entryName);
        if (!name.startsWith(folder) || name.equals(folder)) return null;

        String path = name.substring(folder.length());
        String top = path.split("/", 2)[0].toLowerCase(Locale.ROOT);
        return PLAYER_DIRS.contains(top) || top.equals(DATAPACKS) || top.equals("session.lock") ? null : path;
    }

    private static String slashes(String name) {
        return name.replace('\\', '/');
    }

    WorldVersion version() throws IOException {
        return WorldVersion.of(level);
    }

    /** 最後まで読んで壊れていないことを確かめる。大きなワールドでは時間がかかる */
    void verify(WorldVersion serverVersion) throws IOException {
        // 古い版のフォルダの構成は、サーバーが起動するときに変換する
        boolean older = version().dataVersion() < serverVersion.dataVersion();
        if (paths().noneMatch(path -> path.endsWith(".mca")
                && (path.startsWith(OVERWORLD) || older && path.startsWith(OLD_OVERWORLD)))) {
            throw broken("オーバーワールドの地形がありません");
        }
        // ".." で外を指すパスは、承認された後ではなくここで断る
        if (paths().anyMatch(path -> List.of(path.split("/")).contains(".."))) {
            throw broken("不正なパスを含んでいます");
        }
        WorldArchive.verify(zip);
    }

    int countRegionFiles() {
        return (int) paths().filter(path -> ("/" + path).contains("/region/") && path.endsWith(".mca")).count();
    }

    /** 提案に入っているデータパックの名前。取り込まないことを知らせるために使う */
    List<String> datapacks() {
        String prefix = folder + DATAPACKS + "/";
        return zip.stream().map(entry -> slashes(entry.getName()))
                .filter(name -> name.startsWith(prefix) && name.length() > prefix.length())
                .map(name -> name.substring(prefix.length()).split("/")[0])
                .distinct().sorted().toList();
    }

    Instant lastPlayedAt() {
        return level.get("LastPlayed") instanceof Long millis && millis > 0 ? Instant.ofEpochMilli(millis) : null;
    }

    void extract(Path target) throws IOException {
        WorldArchive.extract(zip, target, this::relative);
    }

    /** サーバー側のプレイヤーの情報を、新しいワールドへ写す */
    static void copyPlayers(Path from, Path to) throws IOException {
        for (String name : PLAYER_DIRS) {
            Path source = from.resolve(name);
            if (!Files.isDirectory(source)) continue;

            List<Path> files;
            try (Stream<Path> walk = Files.walk(source)) {
                files = walk.filter(Files::isRegularFile).toList();
            }
            for (Path file : files) {
                Path target = to.resolve(from.relativize(file).toString());
                Files.createDirectories(target.getParent());
                Files.copy(file, target);
            }
        }
    }

    /** 取り込むファイルのパス */
    private Stream<String> paths() {
        return zip.stream().filter(entry -> !entry.isDirectory())
                .map(entry -> relative(entry.getName()))
                .filter(path -> path != null && !path.endsWith("/"));
    }

    private static WorldTaskException broken(String message) {
        return new WorldTaskException(WorldErrorCode.BROKEN_WORLD, message);
    }

    @Override
    public void close() throws IOException {
        zip.close();
    }
}
