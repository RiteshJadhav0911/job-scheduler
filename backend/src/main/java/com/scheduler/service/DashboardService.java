package com.scheduler.service;

import com.scheduler.dto.response.DashboardMetricsResponse;
import com.scheduler.dto.response.QueueStatsResponse;
import com.scheduler.entity.Queue;
import com.scheduler.entity.enums.JobStatus;
import com.scheduler.entity.enums.WorkerStatus;
import com.scheduler.repository.JobExecutionRepository;
import com.scheduler.repository.JobRepository;
import com.scheduler.repository.QueueRepository;
import com.scheduler.repository.WorkerRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DashboardService {

    private final JobRepository jobRepository;
    private final QueueRepository queueRepository;
    private final WorkerRepository workerRepository;
    private final QueueService queueService;

    public DashboardService(JobRepository jobRepository, QueueRepository queueRepository,
                             WorkerRepository workerRepository, QueueService queueService) {
        this.jobRepository = jobRepository;
        this.queueRepository = queueRepository;
        this.workerRepository = workerRepository;
        this.queueService = queueService;
    }

    public DashboardMetricsResponse metricsForProject(Long projectId) {
        List<Queue> queues = queueRepository.findByProjectId(projectId);
        List<QueueStatsResponse> queueStats = queues.stream().map(queueService::stats).toList();

        long total = queueStats.stream().mapToLong(q -> q.queued() + q.scheduled() + q.claimed()
                + q.running() + q.completed() + q.failed() + q.deadLettered()).sum();
        long completed = queueStats.stream().mapToLong(QueueStatsResponse::completed).sum();
        long failed = queueStats.stream().mapToLong(QueueStatsResponse::failed).sum();
        long deadLettered = queueStats.stream().mapToLong(QueueStatsResponse::deadLettered).sum();

        List<com.scheduler.entity.Worker> workers = workerRepository.findVisibleToProject(projectId);
        long onlineWorkers = workers.stream().filter(w -> w.getStatus() == WorkerStatus.ONLINE).count();
        long totalWorkers = workers.size();

        return new DashboardMetricsResponse(total, completed, failed, deadLettered,
                onlineWorkers, totalWorkers, 0.0, 0.0, queueStats);
    }
}
