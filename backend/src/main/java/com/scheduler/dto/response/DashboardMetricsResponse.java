package com.scheduler.dto.response;
import java.util.List;

public record DashboardMetricsResponse(
        long totalJobs, long completedJobs, long failedJobs, long deadLetteredJobs,
        long onlineWorkers, long totalWorkers,
        double avgExecutionMs, double throughputPerMin,
        List<QueueStatsResponse> queueStats
) {}
