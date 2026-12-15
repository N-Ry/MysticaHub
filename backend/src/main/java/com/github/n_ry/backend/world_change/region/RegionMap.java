package com.github.n_ry.backend.world_change.region;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 地形ファイル 1 つを真上から見た画像（1 ブロック 1 ピクセル）。生成されていない場所は透明になる */
public final class RegionMap {
    public static final int SIZE = RegionFile.SIZE * 16;
    private static final int UNSET = Integer.MIN_VALUE;

    private final int[] colors = new int[SIZE * SIZE];
    private final int[] heights = new int[SIZE * SIZE];
    private final int[] waterDepths = new int[SIZE * SIZE];
    private final boolean hasRoof;

    private RegionMap(boolean hasRoof) {
        this.hasRoof = hasRoof;
        Arrays.fill(heights, UNSET);
    }

    /** @param hasRoof ネザーのように岩盤の天井がある場合は true。天井の下の空間から見下ろす */
    public static BufferedImage render(RegionFile region, boolean hasRoof) {
        RegionMap map = new RegionMap(hasRoof);

        for (int z = 0; z < RegionFile.SIZE; z++) {
            for (int x = 0; x < RegionFile.SIZE; x++) {
                RegionFile.Chunk chunk = region.get(x, z);
                if (chunk == null) continue;
                try {
                    map.draw(chunk.decode(), x * 16, z * 16);
                } catch (IOException | ClassCastException | NullPointerException e) {
                    // サーバーが書き込んでいる途中のチャンクなど。空白にして、ほかの場所は表示する
                    map.clear(x * 16, z * 16);
                }
            }
        }
        return map.toImage();
    }

    @SuppressWarnings("unchecked")
    private void draw(Map<String, Object> chunk, int left, int top) throws IOException {
        if (!ChunkBlocks.isComplete(chunk)) return;

        Map<Integer, Map<String, Object>> sections = new HashMap<>();
        for (Object item : (List<Object>) chunk.get("sections")) {
            Map<String, Object> section = (Map<String, Object>) item;
            if (section.get("block_states") instanceof Map<?, ?> states) {
                sections.put(((Number) section.get("Y")).intValue(), (Map<String, Object>) states);
            }
        }

        // 上から順に見て、全部の列で地面が見つかったら終わる
        boolean[] isOpen = new boolean[256]; // 天井を抜けて、空間に出た列
        Arrays.fill(isOpen, !hasRoof);
        int remaining = 256;

        for (int sectionY : sections.keySet().stream().sorted((a, b) -> b - a).toList()) {
            if (hasRoof && sectionY > 7) continue; // 天井（高さ 127）より上
            if (remaining == 0) return;

            BlockSection section = BlockSection.read(sections.get(sectionY), state -> (String) state.get("Name"));
            int[] palette = section.palette().stream().mapToInt(BlockColors::of).toArray();
            if (!hasRoof && Arrays.stream(palette).allMatch(color -> color == BlockColors.SKIP)) continue;

            for (int column = 0; column < 256; column++) {
                int pixel = (top + column / 16) * SIZE + left + column % 16;
                if (heights[pixel] != UNSET) continue;

                for (int y = 15; y >= 0; y--) {
                    int color = palette[section.paletteIndex(y * 256 + column)];
                    if (!isOpen[column]) {
                        isOpen[column] = color == BlockColors.SKIP;
                    } else if (color == BlockColors.WATER) {
                        waterDepths[pixel]++;
                    } else if (color != BlockColors.SKIP) {
                        colors[pixel] = color;
                        heights[pixel] = sectionY * 16 + y;
                        remaining--;
                        break;
                    }
                }
            }
        }
    }

    private void clear(int left, int top) {
        for (int z = top; z < top + 16; z++) {
            Arrays.fill(heights, z * SIZE + left, z * SIZE + left + 16, UNSET);
            Arrays.fill(waterDepths, z * SIZE + left, z * SIZE + left + 16, 0);
        }
    }

    private BufferedImage toImage() {
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < colors.length; i++) {
            int depth = waterDepths[i];
            if (heights[i] == UNSET && depth == 0) continue;

            int color;
            if (depth > 0) { // 深いほど暗い水の色にする
                color = shade(BlockColors.WATER, Math.max(0.55, 1 - depth * 0.025));
            } else { // 北側より高ければ明るく、低ければ暗くして、起伏を見せる
                int north = i >= SIZE && heights[i - SIZE] != UNSET ? heights[i - SIZE] : heights[i];
                color = shade(colors[i], heights[i] > north ? 1.12 : heights[i] < north ? 0.82 : 0.96);
            }
            image.setRGB(i % SIZE, i / SIZE, 0xFF000000 | color);
        }
        return image;
    }

    private static int shade(int color, double factor) {
        int red = (int) Math.min(255, (color >> 16 & 0xFF) * factor);
        int green = (int) Math.min(255, (color >> 8 & 0xFF) * factor);
        int blue = (int) Math.min(255, (color & 0xFF) * factor);
        return red << 16 | green << 8 | blue;
    }
}
