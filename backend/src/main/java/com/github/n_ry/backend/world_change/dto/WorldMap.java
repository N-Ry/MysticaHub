package com.github.n_ry.backend.world_change.dto;

import java.util.List;

/** 地図の全体像。spawn はスポーン地点が無いディメンションでは null */
public record WorldMap(List<Tile> tiles, Point spawn) {
    /** x と z は地形ファイルの座標（512 ブロック単位）。version は地形が変わると変わる */
    public record Tile(int x, int z, long version) {}

    /** ブロック座標 */
    public record Point(int x, int z) {}
}
