package com.github.n_ry.backend.world_override.dto;

/** @param size 送る ZIP の大きさ（バイト） */
public record CreateOverrideRequest(String title, String comment, long size) {}
