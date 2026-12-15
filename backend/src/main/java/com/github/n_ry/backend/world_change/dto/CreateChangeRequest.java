package com.github.n_ry.backend.world_change.dto;

import com.github.n_ry.backend.world_change.model.WorldChange.Dimension;

/** 座標はブロック単位 */
public record CreateChangeRequest(String title, Dimension dimension, int x1, int z1, int x2, int z2) {}
