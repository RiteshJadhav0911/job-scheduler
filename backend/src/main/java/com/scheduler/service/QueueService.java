package com.scheduler.service;

import com.scheduler.dto.request.CreateQueueRequest;
import com.scheduler.dto.response.QueueStatsResponse;
import com.scheduler.entity.Project;
import com.scheduler.entity.Queue;
import com.scheduler.entity.RetryPolicy;
import com.scheduler.entity.enums.JobStatus;
import com.scheduler.entity.enums.QueueStatus;
import com.scheduler.exception.ApiException;
import com.scheduler.repository.JobRepository;
import com.scheduler.repository.QueueRepository;
import com.scheduler.repository.RetryPolicyRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class QueueService {

    private final QueueRepository queueRepository;
    private final RetryPolicyRepository retryPolicyRepository;
    private final JobRepository jobRepository;

    public QueueService(QueueRepository queueRepository, RetryPolicyRepository retryPolicyRepository,
                         JobRepository jobRepository) {
        this.queueRepository = queueRepository;
        this.retryPolicyRepository = retryPolicyRepository;
        this.jobRepository = jobRepository;
    }

    @Transactional
    public Queue create(Long projectId, CreateQueueRequest req, Project project) {
        Queue queue = new Queue();
        queue.setProject(project);
        queue.setName(req.name());
        queue.setPriority(req.priority() == 0 ? 5 : req.priority());
        queue.setConcurrencyLimit(req.concurrencyLimit());
        queue.setRateLimitPerSec(req.rateLimitPerSec());
        if (req.defaultRetryPolicyId() != null) {
            RetryPolicy policy = retryPolicyRepository.findById(req.defaultRetryPolicyId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Retry policy not found"));
            queue.setDefaultRetryPolicy(policy);
        }
        Instant now = Instant.now();
        queue.setCreatedAt(now);
        queue.setUpdatedAt(now);
        return queueRepository.save(queue);
    }

    public List<Queue> listForProject(Long projectId) {
        return queueRepository.findByProjectId(projectId);
    }

    public Queue getOrThrow(Long id) {
        return queueRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Queue not found"));
    }

    @Transactional
    public Queue setStatus(Long id, QueueStatus status) {
        Queue queue = getOrThrow(id);
        queue.setStatus(status);
        queue.setUpdatedAt(Instant.now());
        return queueRepository.save(queue);
    }

    public QueueStatsResponse stats(Queue queue) {
        return new QueueStatsResponse(
                queue.getId(), queue.getName(), queue.getStatus().name(),
                jobRepository.countByQueueIdAndStatus(queue.getId(), JobStatus.QUEUED),
                jobRepository.countByQueueIdAndStatus(queue.getId(), JobStatus.SCHEDULED),
                jobRepository.countByQueueIdAndStatus(queue.getId(), JobStatus.CLAIMED),
                jobRepository.countByQueueIdAndStatus(queue.getId(), JobStatus.RUNNING),
                jobRepository.countByQueueIdAndStatus(queue.getId(), JobStatus.COMPLETED),
                jobRepository.countByQueueIdAndStatus(queue.getId(), JobStatus.FAILED),
                jobRepository.countByQueueIdAndStatus(queue.getId(), JobStatus.DEAD_LETTERED)
        );
    }
}
