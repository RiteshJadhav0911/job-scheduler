package com.scheduler.service;

import com.scheduler.dto.request.CreateRetryPolicyRequest;
import com.scheduler.entity.Project;
import com.scheduler.entity.RetryPolicy;
import com.scheduler.entity.enums.RetryStrategy;
import com.scheduler.repository.RetryPolicyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class RetryPolicyService {

    private final RetryPolicyRepository repository;

    public RetryPolicyService(RetryPolicyRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public RetryPolicy create(Project project, CreateRetryPolicyRequest req) {
        RetryPolicy policy = new RetryPolicy();
        policy.setProject(project);
        policy.setName(req.name());
        policy.setStrategy(req.strategy() != null ? RetryStrategy.valueOf(req.strategy()) : RetryStrategy.EXPONENTIAL);
        policy.setMaxAttempts(req.maxAttempts() != null ? req.maxAttempts() : 3);
        policy.setBaseDelayMs(req.baseDelayMs() != null ? req.baseDelayMs() : 2000);
        policy.setMaxDelayMs(req.maxDelayMs() != null ? req.maxDelayMs() : 300000);
        policy.setJitter(req.jitter() == null || req.jitter());
        policy.setCreatedAt(Instant.now());
        return repository.save(policy);
    }

    public List<RetryPolicy> listForProject(Long projectId) {
        return repository.findByProjectId(projectId);
    }
}
