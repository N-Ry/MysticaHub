package com.github.n_ry.backend.world_change.model;

import com.github.n_ry.backend.world_change.region.RegionFile;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.util.ArrayList;
import java.util.List;

/** チャンク単位の範囲（両端を含む） */
@Embeddable
public record ChunkArea(
        @Column(nullable = false) int minX,
        @Column(nullable = false) int minZ,
        @Column(nullable = false) int maxX,
        @Column(nullable = false) int maxZ
) {
    public record Position(int x, int z) {
        @Override
        public String toString() {
            return x + " " + z;
        }

        public static Position parse(String text) {
            String[] parts = text.split(" ");
            return new Position(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
        }
    }

    /** ブロック座標の 2 点を含む範囲。チャンクの境界まで広げる */
    public static ChunkArea ofBlocks(int x1, int z1, int x2, int z2) {
        return new ChunkArea(
                Math.min(x1, x2) >> 4, Math.min(z1, z2) >> 4,
                Math.max(x1, x2) >> 4, Math.max(z1, z2) >> 4
        );
    }

    public int width() {
        return maxX - minX + 1;
    }

    public int depth() {
        return maxZ - minZ + 1;
    }

    public boolean contains(int chunkX, int chunkZ) {
        return chunkX >= minX && chunkX <= maxX && chunkZ >= minZ && chunkZ <= maxZ;
    }

    public boolean overlaps(ChunkArea other) {
        return minX <= other.maxX && other.minX <= maxX && minZ <= other.maxZ && other.minZ <= maxZ;
    }

    public ChunkArea expand(int chunks) {
        return new ChunkArea(minX - chunks, minZ - chunks, maxX + chunks, maxZ + chunks);
    }

    /** この範囲にかかる地形ファイル（r.x.z.mca）の座標 */
    public List<Position> regions() {
        List<Position> regions = new ArrayList<>();
        for (int x = Math.floorDiv(minX, RegionFile.SIZE); x <= Math.floorDiv(maxX, RegionFile.SIZE); x++) {
            for (int z = Math.floorDiv(minZ, RegionFile.SIZE); z <= Math.floorDiv(maxZ, RegionFile.SIZE); z++) {
                regions.add(new Position(x, z));
            }
        }
        return regions;
    }
}
