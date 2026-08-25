package com.scheduler.controller;
import com.scheduler.dto.request.CreateProjectRequest;
import com.scheduler.entity.Project;
import com.scheduler.service.ProjectService;
import com.scheduler.util.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @PostMapping
    public Project create(@Valid @RequestBody CreateProjectRequest req) {
        return projectService.create(CurrentUser.id(), req);
    }

    @GetMapping
    public List<Project> list() {
        return projectService.listForUser(CurrentUser.id());
    }

    @GetMapping("/{id}")
    public Project get(@PathVariable Long id) {
        return projectService.getOrThrow(id);
    }
}
