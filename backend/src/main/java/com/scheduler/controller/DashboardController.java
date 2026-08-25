package com.scheduler.controller;
import com.scheduler.dto.response.DashboardMetricsResponse;
import com.scheduler.service.DashboardService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/projects/{projectId}/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/metrics")
    public DashboardMetricsResponse metrics(@PathVariable Long projectId) {
        return dashboardService.metricsForProject(projectId);
    }
}
