package com.scheduler.service;

import com.scheduler.dto.request.CreateProjectRequest;
import com.scheduler.entity.Organization;
import com.scheduler.entity.Project;
import com.scheduler.entity.User;
import com.scheduler.exception.ApiException;
import com.scheduler.repository.ProjectRepository;
import com.scheduler.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final SecureRandom random = new SecureRandom();

    public ProjectService(ProjectRepository projectRepository, UserRepository userRepository) {
        this.projectRepository = projectRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public Project create(Long userId, CreateProjectRequest req) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Unknown user"));
        Organization org = user.getOrganization();

        Project project = new Project();
        project.setOrganization(org);
        project.setName(req.name());
        project.setDescription(req.description());
        project.setCreatedBy(user);
        project.setApiKey(generateApiKey());
        Instant now = Instant.now();
        project.setCreatedAt(now);
        project.setUpdatedAt(now);
        return projectRepository.save(project);
    }

    public List<Project> listForUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Unknown user"));
        return projectRepository.findByOrganizationId(user.getOrganization().getId());
    }

    public Project getOrThrow(Long id) {
        return projectRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Project not found"));
    }

    private String generateApiKey() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return "jsk_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
