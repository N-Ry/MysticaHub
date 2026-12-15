package com.github.n_ry.backend.world_change.region;

import java.io.IOException;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.IntConsumer;

/** チャンクのブロックと、看板やチェストの中身。変更の検出に使う */
public final class ChunkBlocks {
    private static final String AIR = "minecraft:air";
    private static final String WATER = "minecraft:water";

    // 誰も触らなくても、時間の経過で変わる性質
    private static final Set<String> NATURAL_PROPERTIES = Set.of("age", "distance", "moisture", "snowy", "stage");

    // 自然に伸び広がる植物。伸びた分を人の変更と区別できないため、無いものとして比べる
    private static final Set<String> GROWING_PLANTS = Set.of(
            "minecraft:vine", "minecraft:cave_vines", "minecraft:cave_vines_plant",
            "minecraft:weeping_vines", "minecraft:weeping_vines_plant",
            "minecraft:twisting_vines", "minecraft:twisting_vines_plant",
            "minecraft:sugar_cane", "minecraft:cactus", "minecraft:cactus_flower",
            "minecraft:bamboo", "minecraft:bamboo_sapling"
    );

    // 人が変えたと言える中身だけを比べる（かまどの残り時間などは常に変わる）
    private static final List<String> BLOCK_ENTITY_KEYS =
            List.of("id", "Items", "item", "Book", "front_text", "back_text", "patterns", "Command", "profile", "CustomName");

    private static final BlockSection EMPTY = BlockSection.uniform(AIR);

    private final Map<Integer, BlockSection> sections = new HashMap<>();
    private final Map<String, Map<String, Object>> blockEntities = new HashMap<>();

    private ChunkBlocks() {}

    /** 生成が途中のチャンクは、まだ存在しないものとして扱う */
    public static boolean isComplete(Map<String, Object> chunk) {
        return "minecraft:full".equals(chunk.get("Status"));
    }

    @SuppressWarnings("unchecked")
    public static ChunkBlocks of(Map<String, Object> chunk) throws IOException {
        ChunkBlocks blocks = new ChunkBlocks();
        try {
            for (Object item : (List<Object>) chunk.getOrDefault("sections", List.of())) {
                Map<String, Object> section = (Map<String, Object>) item;
                Map<String, Object> states = (Map<String, Object>) section.get("block_states");
                if (states != null) {
                    blocks.sections.put(((Number) section.get("Y")).intValue(), BlockSection.read(states, ChunkBlocks::blockName));
                }
            }
            for (Object item : (List<Object>) chunk.getOrDefault("block_entities", List.of())) {
                Map<String, Object> entity = (Map<String, Object>) item;
                Map<String, Object> content = new HashMap<>(entity);
                content.keySet().retainAll(BLOCK_ENTITY_KEYS);
                blocks.blockEntities.put(entity.get("x") + "," + entity.get("y") + "," + entity.get("z"), content);
            }
            return blocks;
        } catch (ClassCastException | NullPointerException e) {
            throw new IOException("チャンクの内容が不正です", e);
        }
    }

    @SuppressWarnings("unchecked")
    private static String blockName(Map<String, Object> state) {
        String name = Objects.requireNonNull((String) state.get("Name"));

        Map<String, Object> properties = new TreeMap<>((Map<String, Object>) state.getOrDefault("Properties", Map.of()));

        switch (name) {
            case "minecraft:grass_block" -> { // 隣の土に広がる
                return "minecraft:dirt";
            }
            case "minecraft:kelp", "minecraft:kelp_plant", "minecraft:bubble_column" -> {
                return WATER;
            }
            case "minecraft:cave_air", "minecraft:void_air" -> {
                return AIR;
            }
            case WATER, "minecraft:lava" -> { // 水源・溶岩源だけを比べ、流れた先は見ない
                return "0".equals(properties.get("level")) ? name : AIR;
            }
            default -> {
                if (GROWING_PLANTS.contains(name)) return AIR;
            }
        }

        properties.keySet().removeAll(NATURAL_PROPERTIES);
        return properties.isEmpty() ? name : name + properties;
    }

    /** 違うブロックの数。看板やチェストは、中身だけが違う場合も 1 つと数える */
    public int countDifferences(ChunkBlocks other) {
        int[] count = {0};
        forEachDifference(other, column -> count[0]++);
        return count[0];
    }

    /** 高さを問わず、違うブロックがある列（番号は z * 16 + x） */
    public BitSet changedColumns(ChunkBlocks other) {
        BitSet columns = new BitSet(256);
        forEachDifference(other, columns::set);
        return columns;
    }

    private void forEachDifference(ChunkBlocks other, IntConsumer onColumn) {
        Set<Integer> heights = new HashSet<>(sections.keySet());
        heights.addAll(other.sections.keySet());
        for (int y : heights) {
            BlockSection a = sections.getOrDefault(y, EMPTY);
            BlockSection b = other.sections.getOrDefault(y, EMPTY);
            if (a.equals(b)) continue;

            for (int i = 0; i < BlockSection.BLOCKS; i++) {
                if (!a.block(i).equals(b.block(i))) onColumn.accept(i % 256);
            }
        }

        for (Map.Entry<String, Map<String, Object>> entry : blockEntities.entrySet()) {
            Map<String, Object> content = other.blockEntities.get(entry.getKey());
            // 片方にしか無い、または種類が違う場合は、ブロックの違いとして数え済み
            if (content != null && Objects.equals(content.get("id"), entry.getValue().get("id"))
                    && !content.equals(entry.getValue())) {
                onColumn.accept(column(entry.getKey()));
            }
        }
    }

    /** @param position 「x,y,z」の形 */
    private static int column(String position) {
        String[] parts = position.split(",");
        return Math.floorMod(Integer.parseInt(parts[2]), 16) * 16 + Math.floorMod(Integer.parseInt(parts[0]), 16);
    }

    /** 内容が同じなら同じ値になる。前に見たときから、さらに変わったかどうかの判定に使う */
    public int fingerprint() {
        int sum = blockEntities.hashCode();
        for (Map.Entry<Integer, BlockSection> entry : sections.entrySet()) {
            int hash = 0;
            boolean empty = true;
            for (int i = 0; i < BlockSection.BLOCKS; i++) {
                String block = entry.getValue().block(i);
                hash = hash * 31 + block.hashCode();
                empty &= block.equals(AIR);
            }
            if (!empty) sum += hash * 31 + entry.getKey();
        }
        return sum;
    }

    /** コマンドブロックは権限に関わるため、承認する人に知らせる */
    public int countCommandBlocks() {
        int count = 0;
        for (BlockSection section : sections.values()) {
            if (section.palette().stream().noneMatch(ChunkBlocks::isCommandBlock)) continue;
            for (int i = 0; i < BlockSection.BLOCKS; i++) {
                if (isCommandBlock(section.block(i))) count++;
            }
        }
        return count;
    }

    private static boolean isCommandBlock(String block) {
        return block.startsWith("minecraft:") && block.contains("command_block");
    }
}
