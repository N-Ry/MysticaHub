package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.ExportOverview.Dimension;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.dto.WorldOperation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;

/** 今のワールドから、選んだディメンションだけを ZIP にする。サーバーが動いていても壊れないよう、一度ファイルに書き出す */
@Service
public class WorldExportService {
    private static final Logger LOGGER = LoggerFactory.getLogger(WorldExportService.class);

    private static final String DIMENSIONS = "dimensions";

    /** 地形以外で含めないもの。プレイヤーの情報（players 以外は古い版の名前）と、別に管理するデータパック */
    private static final Set<String> EXCLUDED_DIRS =
            Set.of("players", "playerdata", "advancements", "stats", DatapackService.FOLDER);

    private static final Duration KEEP = Duration.ofHours(1);

    private final WorldTaskRunner runner;
    private final WorldLocator worldLocator;
    private final Path exportDir;

    public WorldExportService(
            WorldTaskRunner runner,
            WorldLocator worldLocator,
            @Value("${minecraft.backup.path}") String backupPath
    ) {
        this.runner = runner;
        this.worldLocator = worldLocator;
        this.exportDir = Path.of(backupPath).toAbsolutePath().normalize().resolve("exports");
    }

    public List<Dimension> dimensions() throws IOException {
        Path root = worldLocator.worldDir().resolve(DIMENSIONS);
        TreeMap<String, Long> sizes = new TreeMap<>();

        for (Path file : files(root)) {
            String id = dimensionOf(root.relativize(file));
            if (id != null) sizes.merge(id, file.toFile().length(), Long::sum);
        }
        return sizes.entrySet().stream().map(entry -> new Dimension(entry.getKey(), entry.getValue())).toList();
    }

    /** 書き出しを始める。終わったら、返した ID でファイルを受け取れる */
    public UUID start(Set<String> selected) throws IOException {
        List<String> existing = dimensions().stream().map(Dimension::id).toList();
        if (selected == null || selected.isEmpty() || !existing.containsAll(selected)) {
            throw new WorldTaskException(WorldErrorCode.INVALID_STATE, "選んだディメンションがありません");
        }

        UUID id = UUID.randomUUID();
        runner.start(WorldOperation.EXPORT, () -> {
            Files.createDirectories(exportDir);
            Path partial = exportDir.resolve(id + ".part");
            try {
                runner.whileSavingPaused(() -> write(partial, selected));
                Files.move(partial, file(id), StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(partial);
            }
        });
        return id;
    }

    public Path getFile(UUID id) throws IOException {
        Path file = file(id);
        if (!Files.isRegularFile(file)) throw new NoSuchFileException(id.toString());
        return file;
    }

    /** ダウンロードする人に見せる名前 */
    public String fileName() throws IOException {
        return worldLocator.worldDir().getFileName() + ".zip";
    }

    /** ダウンロードし終える頃には要らなくなるため、しばらくしたら消す */
    @Scheduled(fixedRate = 60 * 60 * 1000)
    void deleteOld() {
        Instant limit = Instant.now().minus(KEEP);
        try {
            for (Path file : files(exportDir)) {
                if (Files.getLastModifiedTime(file).toInstant().isBefore(limit)) Files.deleteIfExists(file);
            }
        } catch (IOException e) {
            LOGGER.warn("書き出したワールドを片付けられませんでした", e);
        }
    }

    private Path file(UUID id) {
        return exportDir.resolve(id + ".zip");
    }

    private void write(Path target, Set<String> selected) throws IOException {
        Path world = worldLocator.worldDir();
        if (!Files.isRegularFile(world.resolve("level.dat"))) {
            throw new WorldTaskException(WorldErrorCode.WORLD_NOT_FOUND, "ワールドが見つかりません");
        }
        List<Path> files = files(world).stream().filter(file -> isIncluded(world.relativize(file), selected)).toList();
        WorldArchive.write(target, world, world.getFileName() + "/", files);
    }

    private static boolean isIncluded(Path path, Set<String> selected) {
        String name = path.getFileName().toString();
        if (name.equals("session.lock") || name.equals("level.dat_old") || name.endsWith(".tmp")) return false;

        String top = path.getName(0).toString();
        if (!top.equals(DIMENSIONS)) return !EXCLUDED_DIRS.contains(top);

        String dimension = dimensionOf(path.subpath(1, path.getNameCount()));
        return dimension != null && selected.contains(dimension);
    }

    /** dimensions からの相対パス（minecraft/overworld/region/r.0.0.mca など）が、どのディメンションのものか */
    private static String dimensionOf(Path path) {
        List<String> parts = new ArrayList<>();
        path.forEach(part -> parts.add(part.toString()));

        // データパックのディメンションは名前に / を含むことがあるため、中身のフォルダの手前までを名前とする
        for (int i = 2; i < parts.size(); i++) {
            if (Set.of("region", "entities", "poi", "data").contains(parts.get(i))) {
                return parts.getFirst() + ":" + String.join("/", parts.subList(1, i));
            }
        }
        return null;
    }

    private static List<Path> files(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> walk = Files.walk(dir)) {
            return walk.filter(Files::isRegularFile).toList();
        }
    }
}
