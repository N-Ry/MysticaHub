package com.github.n_ry.backend.dashboard.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * @param from   集計した最初の日（日本時間）
 * @param to     集計した最後の日。今日
 * @param days   日ごとの件数。0 件の日は含めない
 * @param recent 新しい順
 */
public record ActivityOverview(LocalDate from, LocalDate to, Map<LocalDate, Long> days, List<ActivityItem> recent) {}
