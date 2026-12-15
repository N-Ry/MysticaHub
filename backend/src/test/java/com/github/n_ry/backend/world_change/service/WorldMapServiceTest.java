package com.github.n_ry.backend.world_change.service;

import com.github.n_ry.backend.minecraft_server.service.WorldLocator;
import com.github.n_ry.backend.world_change.dto.WorldMap;
import com.github.n_ry.backend.world_change.model.ChunkArea.Position;
import com.github.n_ry.backend.world_change.model.WorldChange.Dimension;
import com.github.n_ry.backend.world_change.region.RegionFile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WorldMapServiceTest {
    @TempDir
    Path temp;

    private WorldMapService service;

    @BeforeEach
    void setUp() {
        service = new WorldMapService(
                new WorldLocator(temp.toString()), new ChangeStorage(temp.resolve("changes").toString()));
    }

    @Test
    void showsGroundUnderPlantsAndLeavesUngeneratedChunksEmpty() throws Exception {
        RegionFile region = new RegionFile();
        region.set(0, 0, chunk("gold_block", "short_grass", "air"));
        region.set(1, 0, chunk("gold_block"));
        region.set(2, 0, chunk("stone", "water"));
        region.set(3, 0, new RegionFile.Chunk(new byte[]{3, 10, 0}, 1)); // 書き込み途中で切れている
        write(Dimension.OVERWORLD, region, 1000);

        BufferedImage image = tile(Dimension.OVERWORLD);

        assertEquals(image.getRGB(16, 5), image.getRGB(0, 5));
        assertNotEquals(0, image.getRGB(0, 5));
        assertTrue((image.getRGB(32, 5) & 0xFF) > (image.getRGB(32, 5) >> 16 & 0xFF), "水は青い");
        assertEquals(0, image.getRGB(48, 5));
        assertEquals(0, image.getRGB(200, 200));
    }

    @Test
    void looksBelowNetherRoof() throws Exception {
        RegionFile region = new RegionFile();
        region.set(0, 0, chunk("gold_block", "air", "bedrock"));
        write(Dimension.THE_NETHER, region, 1000);
        write(Dimension.OVERWORLD, region, 1000);

        assertNotEquals(tile(Dimension.OVERWORLD).getRGB(5, 5), tile(Dimension.THE_NETHER).getRGB(5, 5));
    }

    @Test
    void redrawsOnlyWhenTerrainChanged() throws Exception {
        RegionFile region = new RegionFile();
        region.set(0, 0, chunk("gold_block"));
        write(Dimension.OVERWORLD, region, 5000);
        int gold = tile(Dimension.OVERWORLD).getRGB(5, 5);

        region.set(0, 0, chunk("diamond_block"));
        write(Dimension.OVERWORLD, region, 5000);
        assertEquals(gold, tile(Dimension.OVERWORLD).getRGB(5, 5));

        // バックアップから復元すると、日時が古くなることもある
        write(Dimension.OVERWORLD, region, 3000);
        assertNotEquals(gold, tile(Dimension.OVERWORLD).getRGB(5, 5));
    }

    @Test
    void listsOnlyExistingTerrain() throws Exception {
        assertEquals(new WorldMap(List.of(), null), service.getMap(Dimension.THE_END));

        write(Dimension.OVERWORLD, new RegionFile(), 1000);
        Path dir = regionFile(Dimension.OVERWORLD).getParent();
        Files.createFile(dir.resolve("r.-1.2.mca")); // Minecraft が作る 0 バイトのファイル
        Files.writeString(dir.resolve("note.txt"), "x");

        assertEquals(List.of(new WorldMap.Tile(0, 0, 1000)), service.getMap(Dimension.OVERWORLD).tiles());
        assertThrows(NoSuchFileException.class, () -> service.getTile(Dimension.OVERWORLD, 9, 9));
    }

    private BufferedImage tile(Dimension dimension) throws IOException {
        return ImageIO.read(service.getTile(dimension, 0, 0).toFile());
    }

    private Path regionFile(Dimension dimension) {
        return ChangeStorage.regionFile(temp.resolve("world").resolve(dimension.folder()), "region", new Position(0, 0));
    }

    private void write(Dimension dimension, RegionFile region, long modifiedAt) throws IOException {
        Path file = regionFile(dimension);
        Files.createDirectories(file.getParent());
        region.write(file);
        Files.setLastModifiedTime(file, FileTime.fromMillis(modifiedAt));
    }

    /** 下から順に、高さ 16 ごとに同じブロックで埋めたチャンク */
    private static RegionFile.Chunk chunk(String... blocks) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.write(3); // 無圧縮
        DataOutputStream out = new DataOutputStream(bytes);
        tag(out, 10, "");
        tag(out, 8, "Status");
        out.writeUTF("minecraft:full");
        tag(out, 9, "sections");
        out.writeByte(10);
        out.writeInt(blocks.length);
        for (int y = 0; y < blocks.length; y++) {
            tag(out, 1, "Y");
            out.writeByte(y);
            tag(out, 10, "block_states");
            tag(out, 9, "palette");
            out.writeByte(10);
            out.writeInt(1);
            tag(out, 8, "Name");
            out.writeUTF("minecraft:" + blocks[y]);
            out.write(new byte[3]); // palette の要素、block_states、section の終わり
        }
        out.writeByte(0);
        return new RegionFile.Chunk(bytes.toByteArray(), 1);
    }

    private static void tag(DataOutputStream out, int type, String name) throws IOException {
        out.writeByte(type);
        out.writeUTF(name);
    }
}
