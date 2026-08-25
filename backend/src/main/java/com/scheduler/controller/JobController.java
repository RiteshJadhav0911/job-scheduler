package com.scheduler.controller;
import com.scheduler.dto.request.CreateJobRequest;
import com.scheduler.entity.Job;
import com.scheduler.entity.enums.JobStatus;
import com.scheduler.service.JobService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/jobs")
public class JobController {

    private final JobService jobService;

    public JobController(JobService jobService) {
        this.jobService = jobService;
    }

    @PostMapping
    public List<Job> create(@Valid @RequestBody CreateJobRequest req) {
        return jobService.create(req);
    }

    @GetMapping("/{id}")
    public Job get(@PathVariable Long id) {
        return jobService.getOrThrow(id);
    }

    @GetMapping
    public Page<Job> list(@RequestParam Long queueId,
                           @RequestParam(required = false) JobStatus status,
                           @RequestParam(defaultValue = "0") int page,
                           @RequestParam(defaultValue = "20") int size) {
        return jobService.list(queueId, status, PageRequest.of(page, size));
    }

    @PostMapping("/dead-letter/{dlqId}/reprocess")
    public Job reprocess(@PathVariable Long dlqId) {
        return jobService.reprocessDeadLetter(dlqId);
    }
}
