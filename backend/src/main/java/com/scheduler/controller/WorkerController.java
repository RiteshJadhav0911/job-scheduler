package com.scheduler.controller;
import com.scheduler.dto.request.JobResultRequest;
import com.scheduler.dto.request.WorkerRegisterRequest;
import com.scheduler.dto.response.ClaimedJobResponse;
import com.scheduler.entity.Job;
import com.scheduler.entity.Project;
import com.scheduler.entity.Worker;
import com.scheduler.service.JobService;
import com.scheduler.service.ProjectService;
import com.scheduler.service.WorkerService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * REST surface a *remote* worker process (running anywhere, in any language) uses to
 * participate in the same claim/heartbeat/retry pipeline as the embedded WorkerPoolManager.
 * This is what makes the platform genuinely "distributed": scaling out means running more
 * of these worker processes, not touching the API server.
 */
@RestController
@RequestMapping("/api/workers")
public class WorkerController {

    private final WorkerService workerService;
    private final JobService jobService;
    private final ProjectService projectService;

    public WorkerController(WorkerService workerService, JobService jobService, ProjectService projectService) {
        this.workerService = workerService;
        this.jobService = jobService;
        this.projectService = projectService;
    }

    @PostMapping("/register")
    public Worker register(@RequestParam Long projectId, @Valid @RequestBody WorkerRegisterRequest req) {
        Project project = projectService.getOrThrow(projectId);
        return workerService.registerOrReconnect(project, req);
    }

    @PostMapping("/{workerId}/heartbeat")
    public void heartbeat(@PathVariable Long workerId, @RequestParam(defaultValue = "0") int currentLoad,
                           @RequestParam(required = false) BigDecimal cpuPercent,
                           @RequestParam(required = false) Integer memoryMb) {
        workerService.heartbeat(workerId, currentLoad, cpuPercent, memoryMb);
    }

    @PostMapping("/{workerId}/claim")
    public ClaimedJobResponse claim(@PathVariable Long workerId, @RequestParam Long queueId) {
        Optional<Job> job = jobService.claimNext(queueId, workerId);
        if (job.isEmpty()) return null;
        Job j = job.get();
        return new ClaimedJobResponse(j.getId(), j.getHandler(), j.getPayload(), j.getAttemptCount(),
                j.getMaxAttempts(), j.getQueue().getId());
    }

    @PostMapping("/jobs/{jobId}/result")
    public void reportResult(@PathVariable Long jobId, @RequestBody JobResultRequest req) {
        long duration = req.durationMs() != null ? req.durationMs() : 0;
        if (req.success()) {
            jobService.complete(jobId, duration);
        } else {
            jobService.fail(jobId, req.errorMessage(), req.stackTrace(), duration);
        }
    }

    @GetMapping
    public List<Worker> list(@RequestParam Long projectId) {
        return workerService.listForProject(projectId);
    }
}
