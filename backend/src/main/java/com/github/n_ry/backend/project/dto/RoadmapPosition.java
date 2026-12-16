package com.github.n_ry.backend.project.dto;

/** @param id 追加する項目の位置では使わない */
public record RoadmapPosition(Long id, double x, double y) {
    private static final double LIMIT = 100_000;

    /** 無限大や NaN が入ると、全員の画面で描画できなくなる */
    public boolean isValid() {
        return Math.abs(x) <= LIMIT && Math.abs(y) <= LIMIT;
    }
}
