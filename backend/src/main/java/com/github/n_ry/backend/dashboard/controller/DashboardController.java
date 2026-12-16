package com.github.n_ry.backend.dashboard.controller;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.dashboard.dto.ActivityItem;
import com.github.n_ry.backend.dashboard.dto.ActivityOverview;
import com.github.n_ry.backend.dashboard.dto.DashboardResponse;
import com.github.n_ry.backend.dashboard.service.ActivityService;
import com.github.n_ry.backend.dashboard.service.DashboardService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** ログインしていれば誰でも使える。役割や閲覧権限による出し分けは service で行う */
@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {
    private final DashboardService dashboardService;
    private final ActivityService activityService;

    public DashboardController(DashboardService dashboardService, ActivityService activityService) {
        this.dashboardService = dashboardService;
        this.activityService = activityService;
    }

    @GetMapping
    public DashboardResponse getDashboard(@AuthenticationPrincipal SecurityUser user) {
        return dashboardService.getDashboard(user);
    }

    @GetMapping("/activity")
    public ActivityOverview getActivity(@AuthenticationPrincipal SecurityUser user) {
        return activityService.getOverview(user);
    }

    @GetMapping("/activity/{date}")
    public List<ActivityItem> getActivityOfDay(
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @AuthenticationPrincipal SecurityUser user
    ) {
        return activityService.getDay(date, user);
    }
}
