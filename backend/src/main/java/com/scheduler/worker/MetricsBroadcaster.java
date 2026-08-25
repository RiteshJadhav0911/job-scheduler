package com.scheduler.worker;

import com.scheduler.entity.Project;
import com.scheduler.repository.ProjectRepository;
import com.scheduler.service.DashboardService;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Pushes live dashboard metrics to subscribed browsers every few seconds via WebSocket. */
@Component
public class MetricsBroadcaster {

    private final SimpMessagingTemplate messagingTemplate;
    private final DashboardService dashboardService;
    private final ProjectRepository projectRepository;

    public MetricsBroadcaster(SimpMessagingTemplate messagingTemplate, DashboardService dashboardService,
                               ProjectRepository projectRepository) {
        this.messagingTemplate = messagingTemplate;
        this.dashboardService = dashboardService;
        this.projectRepository = projectRepository;
    }

    @Scheduled(fixedDelay = 3000)
    public void broadcast() {
        for (Project project : projectRepository.findAll()) {
            var metrics = dashboardService.metricsForProject(project.getId());
            messagingTemplate.convertAndSend("/topic/projects/" + project.getId() + "/metrics", metrics);
        }
    }
}
