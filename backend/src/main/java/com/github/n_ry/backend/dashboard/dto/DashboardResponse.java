package com.github.n_ry.backend.dashboard.dto;

import java.util.List;

/**
 * @param loginMessage 用意されたものが無ければ null
 * @param tasks        0 件のものは含めない
 * @param projectTasks 承認待ち、差し戻し、期日の近い順
 */
public record DashboardResponse(
        String loginMessage, List<DashboardTask> tasks, List<DashboardProjectTask> projectTasks, boolean canOperateServer
) {}
