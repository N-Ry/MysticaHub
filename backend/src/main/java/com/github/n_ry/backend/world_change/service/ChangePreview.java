package com.github.n_ry.backend.world_change.service;

import com.github.n_ry.backend.world_change.model.ChunkArea;
import com.github.n_ry.backend.world_change.model.ChunkArea.Position;
import com.github.n_ry.backend.world_change.model.WorldChange;
import com.github.n_ry.backend.world_change.model.WorldChange.Dimension;
import com.github.n_ry.backend.world_change.region.ChunkBlocks;
import com.github.n_ry.backend.world_change.region.RegionFile;
import com.github.n_ry.backend.world_change.region.RegionMap;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.List;
import java.util.zip.ZipFile;

/**
 * 承認する人が見比べるための、変更前後を真上から見た画像（1 ブロック 1 ピクセル）。
 * 変更前は書き出した時点、変更後は申請の内容を取り込んだ状態で、周りの地形も少し含める。
 */
@Component
public class ChangePreview {
    /** 範囲の外側に含めるチャンク数。画面側（ChangeCompare.jsx）でも、範囲の枠を描くのに使う */
    private static final int MARGIN = 2;
    private static final List<String> NAMES = List.of("before", "after", "changes");

    private static final int HIGHLIGHT = 0xFFFF00FF;

    private final ChangeStorage storage;

    public ChangePreview(ChangeStorage storage) {
        this.storage = storage;
    }

    void create(WorldChange change) throws IOException {
        ChunkArea view = change.getArea().expand(MARGIN);
        BufferedImage before = blank(view);
        BufferedImage after = blank(view);
        BufferedImage changes = blank(view);

        try (ZipFile snapshot = new ZipFile(storage.snapshot(change.getId()).toFile())) {
            for (Position region : view.regions()) {
                RegionFile base = WorldSnapshot.region(snapshot, change, region);
                RegionFile upload = RegionFile.read(
                        ChangeStorage.regionFile(storage.upload(change.getId()), "region", region));
                RegionFile original = new RegionFile();
                RegionFile merged = new RegionFile();

                for (Position chunk : ChangeInspector.chunks(region)) {
                    RegionFile.Chunk current = base.get(chunk.x(), chunk.z());
                    if (change.getArea().contains(chunk.x(), chunk.z())) {
                        RegionFile.Chunk next = upload.get(chunk.x(), chunk.z());
                        ChunkBlocks currentBlocks = ChangeInspector.blocksOf(current);
                        ChunkBlocks nextBlocks = ChangeInspector.blocksOf(next);

                        original.set(chunk.x(), chunk.z(), current);
                        merged.set(chunk.x(), chunk.z(), nextBlocks == null ? current : next);
                        if (currentBlocks != null && nextBlocks != null) {
                            highlight(changes, currentBlocks.changedColumns(nextBlocks), chunk, view);
                        }
                    } else if (view.contains(chunk.x(), chunk.z()) && current != null && !current.isExternal()) {
                        original.set(chunk.x(), chunk.z(), current);
                        merged.set(chunk.x(), chunk.z(), current);
                    }
                }

                draw(before, original, region, view, change.getDimension());
                draw(after, merged, region, view, change.getDimension());
            }
        }

        write(change, "before", before);
        write(change, "after", after);
        write(change, "changes", changes);
    }

    private static void highlight(BufferedImage changes, BitSet columns, Position chunk, ChunkArea view) {
        int left = (chunk.x() - view.minX()) * 16;
        int top = (chunk.z() - view.minZ()) * 16;
        columns.stream().forEach(column -> changes.setRGB(left + column % 16, top + column / 16, HIGHLIGHT));
    }

    private static void draw(BufferedImage target, RegionFile terrain, Position region, ChunkArea view, Dimension dimension) {
        BufferedImage image = RegionMap.render(terrain, dimension == Dimension.THE_NETHER);
        Graphics2D graphics = target.createGraphics();
        graphics.drawImage(image,
                region.x() * RegionMap.SIZE - view.minX() * 16, region.z() * RegionMap.SIZE - view.minZ() * 16, null);
        graphics.dispose();
    }

    private static BufferedImage blank(ChunkArea view) {
        return new BufferedImage(view.width() * 16, view.depth() * 16, BufferedImage.TYPE_INT_ARGB);
    }

    Path image(long id, String name) throws IOException {
        Path file = storage.preview(id, NAMES.contains(name) ? name : "invalid");
        if (!Files.isRegularFile(file)) throw new NoSuchFileException(name);
        return file;
    }

    boolean exists(long id) {
        return Files.exists(storage.preview(id, "changes")); // 最後に書き込む画像
    }

    private void write(WorldChange change, String name, BufferedImage image) throws IOException {
        Path file = storage.preview(change.getId(), name);
        Files.createDirectories(file.getParent());
        ImageIO.write(image, "png", file.toFile());
    }
}
