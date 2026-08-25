package com.scheduler.repository;

import com.scheduler.entity.Job;
import com.scheduler.entity.enums.JobStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface JobRepository extends JpaRepository<Job, Long> {

    // ---------------------------------------------------------------
    // ATOMIC CLAIM — the core of "no two workers ever run the same job".
    //
    // Step 1: lock exactly one eligible row without blocking on rows other
    // transactions already hold (SKIP LOCKED), ordered so higher priority
    // (lower number) and older run_at go first. This runs inside the same
    // @Transactional method as step 2 below.
    // ---------------------------------------------------------------
    @Query(value = """
            SELECT id FROM jobs
            WHERE queue_id = :queueId
              AND status = 'QUEUED'
              AND run_at <= :now
            ORDER BY priority ASC, run_at ASC
            LIMIT 1
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<Long> findNextClaimableJobId(@Param("queueId") Long queueId, @Param("now") Instant now);

    // Step 2: flip it to CLAIMED. The WHERE status='QUEUED' guard is a second
    // safety net — even if two transactions somehow raced to this point, only
    // one UPDATE can win because MySQL still holds the row lock from step 1
    // until commit, and this predicate makes the intent explicit and auditable.
    @Modifying
    @Query("""
            UPDATE Job j SET j.status = 'CLAIMED', j.claimedBy = :workerId,
                              j.claimedAt = :now, j.lockExpiresAt = :leaseExpiry,
                              j.updatedAt = :now
            WHERE j.id = :jobId AND j.status = 'QUEUED'
            """)
    int claimJob(@Param("jobId") Long jobId, @Param("workerId") Long workerId,
                 @Param("now") Instant now, @Param("leaseExpiry") Instant leaseExpiry);

    @Modifying
    @Query("""
            UPDATE Job j SET j.status = 'RUNNING', j.startedAt = :now,
                              j.attemptCount = j.attemptCount + 1, j.updatedAt = :now
            WHERE j.id = :jobId AND j.status = 'CLAIMED'
            """)
    int markRunning(@Param("jobId") Long jobId, @Param("now") Instant now);

    @Modifying
    @Query("""
            UPDATE Job j SET j.status = 'COMPLETED', j.completedAt = :now,
                              j.claimedBy = null, j.lockExpiresAt = null, j.updatedAt = :now
            WHERE j.id = :jobId
            """)
    int markCompleted(@Param("jobId") Long jobId, @Param("now") Instant now);

    @Modifying
    @Query("""
            UPDATE Job j SET j.status = :status, j.runAt = :nextRunAt, j.lastError = :error,
                              j.claimedBy = null, j.lockExpiresAt = null, j.updatedAt = :now
            WHERE j.id = :jobId
            """)
    int markFailedForRetry(@Param("jobId") Long jobId, @Param("status") JobStatus status,
                            @Param("nextRunAt") Instant nextRunAt, @Param("error") String error,
                            @Param("now") Instant now);

    @Modifying
    @Query("""
            UPDATE Job j SET j.status = 'DEAD_LETTERED', j.lastError = :error,
                              j.claimedBy = null, j.lockExpiresAt = null, j.updatedAt = :now
            WHERE j.id = :jobId
            """)
    int markDeadLettered(@Param("jobId") Long jobId, @Param("error") String error, @Param("now") Instant now);

    // Reclaim jobs whose worker lease expired without a heartbeat/completion —
    // i.e. the worker crashed mid-run. They go back to QUEUED so another worker
    // can pick them up; attempt_count already reflects the failed attempt.
    @Query("""
            SELECT j FROM Job j WHERE j.status IN ('CLAIMED','RUNNING') AND j.lockExpiresAt < :now
            """)
    List<Job> findJobsWithExpiredLocks(@Param("now") Instant now);

    @Modifying
    @Query("""
            UPDATE Job j SET j.status = 'QUEUED', j.claimedBy = null, j.lockExpiresAt = null,
                              j.lastError = :error, j.updatedAt = :now
            WHERE j.id = :jobId
            """)
    int reclaimExpiredJob(@Param("jobId") Long jobId, @Param("error") String error, @Param("now") Instant now);

    // Promote DELAYED/SCHEDULED jobs whose run_at has arrived into QUEUED so they
    // become visible to the claim query above.
    @Modifying
    @Query("""
            UPDATE Job j SET j.status = 'QUEUED', j.updatedAt = :now
            WHERE j.status = 'SCHEDULED' AND j.runAt <= :now
            """)
    int promoteDueScheduledJobs(@Param("now") Instant now);

    long countByQueueIdAndStatus(Long queueId, JobStatus status);

    Page<Job> findByQueueIdAndStatus(Long queueId, JobStatus status, Pageable pageable);

    Page<Job> findByQueueId(Long queueId, Pageable pageable);

    List<Job> findByParentJobId(Long parentJobId);

    Optional<Job> findByQueueIdAndIdempotencyKey(Long queueId, String idempotencyKey);
}
