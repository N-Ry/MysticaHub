package com.github.n_ry.backend.world_change.service;

import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.service.WorldLocator;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskException;
import com.github.n_ry.backend.world_change.dto.WorldMap;
import com.github.n_ry.backend.world_change.model.ChunkArea.Position;
import com.github.n_ry.backend.world_change.model.WorldChange.Dimension;
import com.github.n_ry.backend.world_change.region.RegionFile;
import com.github.n_ry.backend.world_change.region.RegionMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** 範囲を選ぶための地図。ワールドは読むだけで、サーバーの稼働中も使える */
@Service
public class WorldMapService {
    private static final Logger LOGGER = LoggerFactory.getLogger(WorldMapService.class);
    private static final Pattern REGION_NAME = Pattern.compile("r\\.(-?\\d{1,6})\\.(-?\\d{1,6})\\.mca");

    private final WorldLocator worldLocator;
    private final ChangeStorage storage;

    public WorldMapService(WorldLocator worldLocator, ChangeStorage storage) {
        this.worldLocator = worldLocator;
        this.storage = storage;
    }

    public WorldMap getMap(Dimension dimension) throws IOException {
        Path world = worldLocator.worldDir();
        Path dir = world.resolve(dimension.folder()).resolve("region");
        if (!Files.isDirectory(dir)) return new WorldMap(List.of(), null);

        List<Path> files;
        try (Stream<Path> list = Files.list(dir)) {
            files = list.toList();
        }
        List<WorldMap.Tile> tiles = new ArrayList<>();
        for (Path file : files) {
            Matcher name = REGION_NAME.matcher(file.getFileName().toString());
            if (name.matches() && Files.size(file) > 0) {
                tiles.add(new WorldMap.Tile(
                        Integer.parseInt(name.group(1)), Integer.parseInt(name.group(2)), version(file)));
            }
        }
        return new WorldMap(tiles, findSpawn(world, dimension));
    }

    /**
     * 地形ファイル 1 つ分の画像。地形が変わっていなければ、前に作ったものを使う。
     * 作る処理は重いため、同時には 1 つだけにする。
     */
    public synchronized Path getTile(Dimension dimension, int x, int z) throws IOException {
        Position region = new Position(x, z);
        Path source = ChangeStorage.regionFile(worldLocator.worldDir().resolve(dimension.folder()), "region", region);
        if (!Files.isRegularFile(source)) throw new NoSuchFileException(source.getFileName().toString());

        Path tile = storage.mapTile(dimension, region);
        long version = version(source);
        if (Files.exists(tile) && version(tile) == version) return tile;

        Files.createDirectories(tile.getParent());
        Path partial = tile.resolveSibling(tile.getFileName() + ".tmp");
        try {
            ImageIO.write(RegionMap.render(RegionFile.read(source), dimension == Dimension.THE_NETHER), "png", partial.toFile());
            Files.setLastModifiedTime(partial, FileTime.fromMillis(version));
            Files.move(partial, tile, StandardCopyOption.REPLACE_EXISTING);
            return tile;
        } catch (NoSuchFileException e) {
            throw e;
        } catch (IOException e) {
            LOGGER.warn("地図を作れませんでした: {}", source.getFileName(), e);
            throw new WorldTaskException(WorldErrorCode.FAILED, "地図を作れませんでした");
        } finally {
            Files.deleteIfExists(partial);
        }
    }

    private static long version(Path file) throws IOException {
        return Files.getLastModifiedTime(file).toMillis();
    }

    /** 読めなくても地図は使えるため、その場合は null にする */
    private static WorldMap.Point findSpawn(Path world, Dimension dimension) {
        try {
            if (WorldSnapshot.levelData(world).get("spawn") instanceof Map<?, ?> spawn
                    && ("minecraft:" + dimension.name().toLowerCase()).equals(spawn.get("dimension"))
                    && spawn.get("pos") instanceof IntBuffer position && position.limit() == 3) {
                return new WorldMap.Point(position.get(0), position.get(2));
            }
        } catch (IOException e) {
            LOGGER.warn("スポーン地点を読み込めませんでした", e);
        }
        return null;
    }
}
