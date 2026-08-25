package com.scheduler.controller;
import com.scheduler.dto.request.CreateQueueRequest;
import com.scheduler.dto.response.QueueStatsResponse;
import com.scheduler.entity.Project;
import com.scheduler.entity.Queue;
import com.scheduler.entity.enums.QueueStatus;
import com.scheduler.service.ProjectService;
import com.scheduler.service.QueueService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/projects/{projectId}/queues")
public class QueueController {

    private final QueueService queueService;
    private final ProjectService projectService;

    public QueueController(QueueService queueService, ProjectService projectService) {
        this.queueService = queueService;
        this.projectService = projectService;
    }

    @PostMapping
    public Queue create(@PathVariable Long projectId, @Valid @RequestBody CreateQueueRequest req) {
        Project project = projectService.getOrThrow(projectId);
        return queueService.create(projectId, req, project);
    }

    @GetMapping
    public List<Queue> list(@PathVariable Long projectId) {
        return queueService.listForProject(projectId);
    }

    @GetMapping("/{queueId}")
    public Queue get(@PathVariable Long projectId, @PathVariable Long queueId) {
        return queueService.getOrThrow(queueId);
    }

    @GetMapping("/{queueId}/stats")
    public QueueStatsResponse stats(@PathVariable Long projectId, @PathVariable Long queueId) {
        return queueService.stats(queueService.getOrThrow(queueId));
    }

    @PostMapping("/{queueId}/pause")
    public Queue pause(@PathVariable Long projectId, @PathVariable Long queueId) {
        return queueService.setStatus(queueId, QueueStatus.PAUSED);
    }

    @PostMapping("/{queueId}/resume")
    public Queue resume(@PathVariable Long projectId, @PathVariable Long queueId) {
        return queueService.setStatus(queueId, QueueStatus.ACTIVE);
    }
}
