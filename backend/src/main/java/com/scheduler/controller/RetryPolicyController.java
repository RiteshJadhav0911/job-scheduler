package com.scheduler.controller;
import com.scheduler.dto.request.CreateRetryPolicyRequest;
import com.scheduler.entity.Project;
import com.scheduler.entity.RetryPolicy;
import com.scheduler.service.ProjectService;
import com.scheduler.service.RetryPolicyService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/projects/{projectId}/retry-policies")
public class RetryPolicyController {

    private final RetryPolicyService retryPolicyService;
    private final ProjectService projectService;

    public RetryPolicyController(RetryPolicyService retryPolicyService, ProjectService projectService) {
        this.retryPolicyService = retryPolicyService;
        this.projectService = projectService;
    }

    @PostMapping
    public RetryPolicy create(@PathVariable Long projectId, @Valid @RequestBody CreateRetryPolicyRequest req) {
        Project project = projectService.getOrThrow(projectId);
        return retryPolicyService.create(project, req);
    }

    @GetMapping
    public List<RetryPolicy> list(@PathVariable Long projectId) {
        return retryPolicyService.listForProject(projectId);
    }
}
