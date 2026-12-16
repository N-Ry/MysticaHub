package com.github.n_ry.backend.dashboard.dto;

import java.util.List;

/**
 * @param loginMessage 用意されたものが無ければ null
 * @param tasks        0 件のものは含めない
 */
public record DashboardResponse(String loginMessage, List<DashboardTask> tasks, boolean canOperateServer) {}
