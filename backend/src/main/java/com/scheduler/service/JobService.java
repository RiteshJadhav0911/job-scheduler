package com.scheduler.service;

import com.scheduler.dto.request.CreateJobRequest;
import com.scheduler.entity.*;
import com.scheduler.entity.enums.JobStatus;
import com.scheduler.entity.enums.JobType;
import com.scheduler.exception.ApiException;
import com.scheduler.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Owns the job lifecycle: Queued -> Scheduled -> Claimed -> Running -> Completed,
 * with Failed/retry and Dead-Lettering as the unhappy paths. See docs/design-decisions.md
 * for why claiming is done via SELECT ... FOR UPDATE SKIP LOCKED rather than a separate
 * message broker, and why leases (lock_expires_at) exist instead of trusting workers to
 * always report back.
 */
@Service
public class JobService {

    private final JobRepository jobRepository;
    private final QueueRepository queueRepository;
    private final RetryPolicyRepository retryPolicyRepository;
    private final JobExecutionRepository jobExecutionRepository;
    private final JobLogRepository jobLogRepository;
    private final DeadLetterJobRepository deadLetterJobRepository;

    // How long a worker has to finish (or heartbeat) a claimed job before another
    // worker is allowed to reclaim it. Kept separate from the retry-policy delay,
    // which governs the *next attempt* after a genuine failure.
    private static final long CLAIM_LEASE_SECONDS = 120;

    public JobService(JobRepository jobRepository, QueueRepository queueRepository,
                       RetryPolicyRepository retryPolicyRepository, JobExecutionRepository jobExecutionRepository,
                       JobLogRepository jobLogRepository, DeadLetterJobRepository deadLetterJobRepository) {
        this.jobRepository = jobRepository;
        this.queueRepository = queueRepository;
        this.retryPolicyRepository = retryPolicyRepository;
        this.jobExecutionRepository = jobExecutionRepository;
        this.jobLogRepository = jobLogRepository;
        this.deadLetterJobRepository = deadLetterJobRepository;
    }

    // ------------------------------------------------------------------
    // Creation
    // ------------------------------------------------------------------
    @Transactional
    public List<Job> create(CreateJobRequest req) {
        Queue queue = queueRepository.findById(req.queueId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Queue not found"));

        if (req.idempotencyKey() != null) {
            Optional<Job> existing = jobRepository.findByQueueIdAndIdempotencyKey(queue.getId(), req.idempotencyKey());
            if (existing.isPresent()) {
                return List.of(existing.get()); // idempotent replay — no duplicate created
            }
        }

        JobType type = JobType.valueOf(req.jobType());
        RetryPolicy policy = req.retryPolicyId() != null
                ? retryPolicyRepository.findById(req.retryPolicyId()).orElse(queue.getDefaultRetryPolicy())
                : queue.getDefaultRetryPolicy();

        if (type == JobType.BATCH) {
            return createBatch(queue, req, policy);
        }

        Job job = buildJob(queue, req, policy, type, null);
        jobRepository.save(job);
        return List.of(job);
    }

    private List<Job> createBatch(Queue queue, CreateJobRequest req, RetryPolicy policy) {
        Job parent = buildJob(queue, req, policy, JobType.BATCH, null);
        parent.setStatus(JobStatus.COMPLETED); // parent is a logical grouping row, not itself executed
        parent.setCompletedAt(Instant.now());
        jobRepository.save(parent);

        List<Job> children = new ArrayList<>();
        if (req.batchPayloads() != null) {
            for (String childPayload : req.batchPayloads()) {
                Job child = buildJob(queue, req, policy, JobType.IMMEDIATE, parent);
                child.setPayload(childPayload);
                jobRepository.save(child);
                children.add(child);
            }
        }
        return children;
    }

    private Job buildJob(Queue queue, CreateJobRequest req, RetryPolicy policy, JobType type, Job parent) {
        Job job = new Job();
        job.setQueue(queue);
        job.setParentJob(parent);
        job.setJobType(type);
        job.setHandler(req.handler());
        job.setPayload(req.payload());
        job.setPriority(req.priority() != null ? req.priority() : queue.getPriority());
        job.setRetryPolicy(policy);
        job.setMaxAttempts(req.maxAttempts() != null ? req.maxAttempts() : (policy != null ? policy.getMaxAttempts() : 3));
        job.setIdempotencyKey(req.idempotencyKey());

        Instant now = Instant.now();
        job.setCreatedAt(now);
        job.setUpdatedAt(now);

        Instant runAt = now;
        JobStatus status = JobStatus.QUEUED;
        if (type == JobType.DELAYED && req.delayMs() != null) {
            runAt = now.plusMillis(req.delayMs());
            status = JobStatus.SCHEDULED;
        } else if (type == JobType.SCHEDULED && req.runAt() != null) {
            runAt = Instant.parse(req.runAt());
            status = JobStatus.SCHEDULED;
        }
        job.setRunAt(runAt);
        job.setStatus(status);
        return job;
    }

    // ------------------------------------------------------------------
    // Claiming — called by the worker dispatcher, one queue at a time.
    // REQUIRES_NEW + row-level locking (FOR UPDATE SKIP LOCKED) so concurrent
    // workers polling the same queue never receive the same job.
    // ------------------------------------------------------------------
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<Job> claimNext(Long queueId, Long workerId) {
        Instant now = Instant.now();
        Optional<Long> jobId = jobRepository.findNextClaimableJobId(queueId, now);
        if (jobId.isEmpty()) {
            return Optional.empty();
        }
        Instant lease = now.plus(CLAIM_LEASE_SECONDS, ChronoUnit.SECONDS);
        int updated = jobRepository.claimJob(jobId.get(), workerId, now, lease);
        if (updated == 0) {
            // Lost a race between the SELECT and the UPDATE (extremely rare given the row
            // lock, but the guard costs nothing) — caller's poll loop will just try again.
            return Optional.empty();
        }
        Job job = jobRepository.findById(jobId.get()).orElseThrow();
        jobRepository.markRunning(job.getId(), Instant.now());
        return jobRepository.findById(job.getId());
    }

    // ------------------------------------------------------------------
    // Completion / failure reported back by the dispatcher after running the handler
    // ------------------------------------------------------------------
    @Transactional
    public void complete(Long jobId, long durationMs) {
        Job job = getOrThrow(jobId);
        Instant now = Instant.now();
        jobRepository.markCompleted(jobId, now);
        recordExecution(job, job.getAttemptCount(), com.scheduler.entity.enums.ExecutionStatus.SUCCEEDED,
                null, null, durationMs);
        log(job, com.scheduler.entity.enums.LogLevel.INFO, "Job completed successfully");
    }

    @Transactional
    public void fail(Long jobId, String errorMessage, String stackTrace, long durationMs) {
        Job job = getOrThrow(jobId);
        recordExecution(job, job.getAttemptCount(), com.scheduler.entity.enums.ExecutionStatus.FAILED,
                errorMessage, stackTrace, durationMs);

        int maxAttempts = job.getMaxAttempts();
        RetryPolicy policy = job.getRetryPolicy();

        if (job.getAttemptCount() >= maxAttempts) {
            moveToDeadLetter(job, errorMessage);
            return;
        }

        long delayMs = policy != null ? policy.computeDelayMs(job.getAttemptCount() + 1) : 2000;
        Instant nextRunAt = Instant.now().plusMillis(delayMs);
        jobRepository.markFailedForRetry(jobId, JobStatus.SCHEDULED, nextRunAt, errorMessage, Instant.now());
        log(job, com.scheduler.entity.enums.LogLevel.WARN,
                "Attempt " + job.getAttemptCount() + " failed, retrying at " + nextRunAt + ": " + errorMessage);
    }

    @Transactional
    public void moveToDeadLetter(Job job, String finalError) {
        jobRepository.markDeadLettered(job.getId(), finalError, Instant.now());

        DeadLetterJob dlq = new DeadLetterJob();
        dlq.setOriginalJobId(job.getId());
        dlq.setQueue(job.getQueue());
        dlq.setHandler(job.getHandler());
        dlq.setPayload(job.getPayload());
        dlq.setAttemptCount(job.getAttemptCount());
        dlq.setFinalError(finalError);
        dlq.setMovedAt(Instant.now());
        deadLetterJobRepository.save(dlq);

        log(job, com.scheduler.entity.enums.LogLevel.ERROR,
                "Job exhausted " + job.getAttemptCount() + " attempts, moved to Dead Letter Queue: " + finalError);
    }

    @Transactional
    public Job reprocessDeadLetter(Long dlqId) {
        DeadLetterJob dlq = deadLetterJobRepository.findById(dlqId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DLQ entry not found"));
        Job replay = new Job();
        replay.setQueue(dlq.getQueue());
        replay.setJobType(JobType.IMMEDIATE);
        replay.setStatus(JobStatus.QUEUED);
        replay.setHandler(dlq.getHandler());
        replay.setPayload(dlq.getPayload());
        replay.setPriority(dlq.getQueue().getPriority());
        replay.setMaxAttempts(3);
        Instant now = Instant.now();
        replay.setRunAt(now);
        replay.setCreatedAt(now);
        replay.setUpdatedAt(now);
        jobRepository.save(replay);

        dlq.setReprocessed(true);
        dlq.setReprocessedJobId(replay.getId());
        deadLetterJobRepository.save(dlq);
        return replay;
    }

    // ------------------------------------------------------------------
    // Reliability sweeps — called by SchedulerTickService
    // ------------------------------------------------------------------
    @Transactional
    public int promoteDueJobs() {
        return jobRepository.promoteDueScheduledJobs(Instant.now());
    }

    @Transactional
    public int reclaimExpiredLeases() {
        List<Job> stuck = jobRepository.findJobsWithExpiredLocks(Instant.now());
        for (Job job : stuck) {
            recordExecution(job, job.getAttemptCount(), com.scheduler.entity.enums.ExecutionStatus.TIMED_OUT,
                    "Worker lease expired (worker likely crashed)", null, 0);
            if (job.getAttemptCount() >= job.getMaxAttempts()) {
                moveToDeadLetter(job, "Worker lease expired and max attempts reached");
            } else {
                jobRepository.reclaimExpiredJob(job.getId(), "Reclaimed after worker lease expiry", Instant.now());
            }
        }
        return stuck.size();
    }

    // ------------------------------------------------------------------
    // Queries
    // ------------------------------------------------------------------
    public Page<Job> list(Long queueId, JobStatus status, Pageable pageable) {
        if (status != null) {
            return jobRepository.findByQueueIdAndStatus(queueId, status, pageable);
        }
        return jobRepository.findByQueueId(queueId, pageable);
    }

    public Job getOrThrow(Long id) {
        return jobRepository.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Job not found"));
    }

    private void recordExecution(Job job, int attemptNumber, com.scheduler.entity.enums.ExecutionStatus status,
                                  String error, String stackTrace, long durationMs) {
        JobExecution execution = new JobExecution();
        execution.setJob(job);
        execution.setAttemptNumber(Math.max(attemptNumber, 1));
        execution.setStatus(status);
        Instant finish = Instant.now();
        execution.setStartedAt(finish.minusMillis(durationMs));
        execution.setFinishedAt(finish);
        execution.setDurationMs(durationMs);
        execution.setErrorMessage(error);
        execution.setStackTrace(stackTrace);
        jobExecutionRepository.save(execution);
    }

    private void log(Job job, com.scheduler.entity.enums.LogLevel level, String message) {
        JobLog jobLog = new JobLog();
        jobLog.setJob(job);
        jobLog.setLevel(level);
        jobLog.setMessage(message);
        jobLog.setLoggedAt(Instant.now());
        jobLogRepository.save(jobLog);
    }
}
