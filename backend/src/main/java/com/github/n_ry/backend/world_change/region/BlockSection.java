package com.github.n_ry.backend.world_change.region;

import java.io.IOException;
import java.nio.LongBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** チャンクを高さ 16 ごとに区切った 1 区画のブロック。並びは y → z → x の順 */
record BlockSection(List<String> palette, LongBuffer data, int bits) {
    static final int BLOCKS = 16 * 16 * 16;

    /** @param naming ブロックの Name と Properties から、扱いたい名前を決める */
    @SuppressWarnings("unchecked")
    static BlockSection read(Map<String, Object> states, Function<Map<String, Object>, String> naming) throws IOException {
        List<String> palette = new ArrayList<>();
        for (Object item : (List<Object>) states.get("palette")) {
            palette.add(naming.apply((Map<String, Object>) item));
        }
        if (palette.isEmpty()) throw new IOException("ブロックの一覧がありません");
        if (palette.size() == 1) return uniform(palette.getFirst());

        LongBuffer data = (LongBuffer) states.get("data");
        int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(palette.size() - 1));
        if (bits > 12 || data.limit() != Math.ceilDiv(BLOCKS, 64 / bits)) {
            throw new IOException("ブロックの配置が不正です");
        }

        BlockSection section = new BlockSection(palette, data, bits);
        for (int i = 0; i < BLOCKS; i++) {
            if (section.paletteIndex(i) >= palette.size()) throw new IOException("ブロックの配置が不正です");
        }
        return section;
    }

    static BlockSection uniform(String block) {
        return new BlockSection(List.of(block), null, 0);
    }

    String block(int index) {
        return palette.get(paletteIndex(index));
    }

    int paletteIndex(int index) {
        if (data == null) return 0;
        int perLong = 64 / bits;
        return (int) (data.get(index / perLong) >>> (index % perLong * bits)) & ((1 << bits) - 1);
    }
}
