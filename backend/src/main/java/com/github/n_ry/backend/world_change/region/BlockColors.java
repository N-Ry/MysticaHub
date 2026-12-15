package com.github.n_ry.backend.world_change.region;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 地図に使うブロックの色。ブロックは版が上がるたびに増えるため、名前に含まれる語から決める。
 */
final class BlockColors {
    /** 地図には描かず、下のブロックを見る */
    static final int SKIP = -1;
    static final int WATER = 0x3F76E4;
    private static final int UNKNOWN = 0x8A8A8A;

    private static final Set<String> SKIPPED = Set.of(
            "air", "cave_air", "void_air", "barrier", "light", "structure_void", "ladder", "lever", "tripwire",
            "tripwire_hook", "redstone_wire", "repeater", "comparator", "cobweb", "fire", "soul_fire", "end_rod", "chain",
            "short_grass", "tall_grass", "short_dry_grass", "tall_dry_grass", "fern", "large_fern", "dead_bush", "bush",
            "firefly_bush", "leaf_litter", "wildflowers", "pink_petals", "vine", "glow_lichen", "sculk_vein",
            "dandelion", "poppy", "blue_orchid", "allium", "azure_bluet", "oxeye_daisy", "cornflower",
            "lily_of_the_valley", "wither_rose", "torchflower", "sunflower", "lilac", "rose_bush", "peony",
            "pitcher_plant", "open_eyeblossom", "closed_eyeblossom", "cactus_flower", "brown_mushroom", "red_mushroom",
            "crimson_roots", "warped_roots", "nether_sprouts", "crimson_fungus", "warped_fungus"
    );
    private static final String[] SKIPPED_PARTS = {"torch", "button", "pressure_plate", "sapling", "tulip", "_sign", "rail"};

    private static final Set<String> WATER_BLOCKS =
            Set.of("water", "bubble_column", "kelp", "kelp_plant", "seagrass", "tall_seagrass");

    /** 上にあるものほど優先する */
    private static final Map<String, Integer> PARTS = new LinkedHashMap<>();

    static {
        // 自然の地形
        put(0x7FB238, "grass_block");
        put(0x4C7A2B, "leaves", "azalea", "lily_pad", "moss", "bamboo", "sugar_cane", "cactus", "melon_stem", "pumpkin_stem");
        put(0xC9A83A, "wheat", "hay_block");
        put(0x6E8F35, "carrots", "potatoes", "beetroots");
        put(0xBE6621, "red_sand");
        put(0x6F5A48, "soul_sand", "soul_soil");
        put(0xD9CFA0, "sand", "end_stone", "bone_block");
        put(0xF5FAFA, "snow");
        put(0x91B7FD, "ice");
        put(0x8B6A4A, "dirt", "farmland", "rooted");
        put(0x7A5A35, "podzol");
        put(0x6F6265, "mycelium");
        put(0x3C3A3B, "mud");
        put(0x86807E, "gravel");
        put(0xA0A6B3, "clay");
        put(0xD96415, "lava", "magma", "shroomlight", "glowstone");
        put(0x702E2E, "netherrack", "nether_brick", "nether_wart", "crimson_nylium");
        put(0x2B7A75, "warped");
        put(0x7E3A56, "crimson");
        put(0x3B3B44, "basalt", "blackstone", "obsidian", "coal_block", "netherite", "sculk", "bedrock");
        put(0x54545A, "deepslate");
        put(0xA97BA9, "purpur", "chorus", "amethyst");
        put(0x5FA59B, "prismarine", "sea_lantern");

        // 建材
        put(0xBFD7DC, "glass");
        put(0xEAE5DE, "quartz", "calcite", "diorite", "iron_block");
        put(0x9C7060, "granite");
        put(0x6C6D66, "tuff");
        put(0xC0694D, "copper");
        put(0x4FAB90, "oxidized", "weathered");
        put(0xF6D03D, "gold_block");
        put(0x62EDE4, "diamond_block");
        put(0x2ACB58, "emerald_block", "slime");
        put(0x1F4390, "lapis_block");
        put(0xB01805, "redstone_block", "tnt");
        put(0x97614F, "bricks_");
        put(0x7A7A7A, "stone", "cobble", "andesite", "ore", "gravel");

        // 木材
        put(0x725430, "spruce");
        put(0xC0AF79, "birch");
        put(0xA07351, "jungle");
        put(0xA85A32, "acacia");
        put(0xE2B2AC, "cherry");
        put(0x432B14, "dark_oak");
        put(0x763631, "mangrove");
        put(0xE3D9D8, "pale_oak");
        put(0xA2824E, "oak", "planks", "log", "wood", "chest", "barrel", "crafting", "bookshelf", "lectern", "beehive", "bee_nest");
        put(0xC5701A, "pumpkin", "jack_o");
        put(0x6F9A22, "melon");
    }

    private static final Map<String, Integer> DYES = new LinkedHashMap<>();

    static {
        DYES.put("white", 0xE9ECEC);
        DYES.put("light_gray", 0x8E8E86);
        DYES.put("light_blue", 0x3AAFD9);
        DYES.put("orange", 0xF07613);
        DYES.put("magenta", 0xBD44B3);
        DYES.put("yellow", 0xF8C627);
        DYES.put("lime", 0x70B919);
        DYES.put("pink", 0xED8DAC);
        DYES.put("gray", 0x3E4447);
        DYES.put("cyan", 0x158991);
        DYES.put("purple", 0x792AAC);
        DYES.put("blue", 0x35399D);
        DYES.put("brown", 0x724728);
        DYES.put("green", 0x546D1B);
        DYES.put("red", 0xA12722);
        DYES.put("black", 0x141519);
    }

    private static final String[] DYED_PARTS =
            {"wool", "carpet", "concrete", "terracotta", "stained_glass", "_bed", "shulker_box", "candle"};

    private static final Map<String, Integer> CACHE = new ConcurrentHashMap<>();

    private BlockColors() {}

    /** @param block 「minecraft:」付きの名前 */
    static int of(String block) {
        return CACHE.computeIfAbsent(block, BlockColors::find);
    }

    private static int find(String block) {
        String name = block.substring(block.indexOf(':') + 1);

        if (WATER_BLOCKS.contains(name)) return WATER;
        if (SKIPPED.contains(name) || containsAny(name, SKIPPED_PARTS)) return SKIP;

        if (containsAny(name, DYED_PARTS)) {
            for (Map.Entry<String, Integer> dye : DYES.entrySet()) {
                if (name.startsWith(dye.getKey() + "_")) return dye.getValue();
            }
            if (name.contains("terracotta")) return 0x985E43;
        }
        if (name.equals("bricks") || name.startsWith("brick_")) return 0x97614F;

        for (Map.Entry<String, Integer> part : PARTS.entrySet()) {
            if (name.contains(part.getKey())) return part.getValue();
        }
        return UNKNOWN;
    }

    private static boolean containsAny(String name, String[] parts) {
        for (String part : parts) {
            if (name.contains(part)) return true;
        }
        return false;
    }

    private static void put(int color, String... parts) {
        for (String part : parts) PARTS.putIfAbsent(part, color);
    }
}
