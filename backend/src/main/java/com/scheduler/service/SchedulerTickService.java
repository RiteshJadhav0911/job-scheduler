package com.scheduler.service;

import com.scheduler.entity.Job;
import com.scheduler.entity.ScheduledJob;
import com.scheduler.entity.enums.JobStatus;
import com.scheduler.entity.enums.JobType;
import com.scheduler.repository.JobRepository;
import com.scheduler.repository.ScheduledJobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * The single background "clock" of the system. Runs on every node in a cluster deployment;
 * each tick's SQL is either idempotent (promoteDueJobs) or protected by the same row-locking
 * pattern used for job claiming, so running it on multiple instances is safe — see
 * docs/design-decisions.md ("Why polling instead of a dedicated leader election").
 */
@Service
public class SchedulerTickService {

    private static final Logger log = LoggerFactory.getLogger(SchedulerTickService.class);

    private final JobService jobService;
    private final WorkerService workerService;
    private final ScheduledJobRepository scheduledJobRepository;
    private final JobRepository jobRepository;
    private final CronService cronService;

    public SchedulerTickService(JobService jobService, WorkerService workerService,
                                 ScheduledJobRepository scheduledJobRepository, JobRepository jobRepository,
                                 CronService cronService) {
        this.jobService = jobService;
        this.workerService = workerService;
        this.scheduledJobRepository = scheduledJobRepository;
        this.jobRepository = jobRepository;
        this.cronService = cronService;
    }

    // 1) Promote DELAYED/SCHEDULED jobs whose run_at has arrived into QUEUED.
    @Scheduled(fixedDelayString = "${scheduler.scheduling.tick-interval-ms:1000}")
    public void promoteDueJobs() {
        int promoted = jobService.promoteDueJobs();
        if (promoted > 0) log.debug("Promoted {} due jobs to QUEUED", promoted);
    }

    // 2) Fire cron definitions whose next_run_at has passed: enqueue a fresh Job and
    //    advance next_run_at so it doesn't fire twice.
    @Scheduled(fixedDelayString = "${scheduler.scheduling.tick-interval-ms:1000}")
    @Transactional
    public void fireDueCronJobs() {
        Instant now = Instant.now();
        for (ScheduledJob def : scheduledJobRepository.findByActiveTrueAndNextRunAtLessThanEqual(now)) {
            Job job = new Job();
            job.setQueue(def.getQueue());
            job.setJobType(JobType.RECURRING);
            job.setStatus(JobStatus.QUEUED);
            job.setHandler(def.getHandler());
            job.setPayload(def.getPayloadTemplate());
            job.setPriority(def.getQueue().getPriority());
            job.setRetryPolicy(def.getRetryPolicy());
            job.setMaxAttempts(def.getRetryPolicy() != null ? def.getRetryPolicy().getMaxAttempts() : 3);
            job.setRunAt(now);
            job.setCreatedAt(now);
            job.setUpdatedAt(now);
            jobRepository.save(job);

            ZonedDateTime next = cronService.nextFireTime(def.getCronExpression(), def.getTimezone(),
                    now.atZone(ZoneId.of(def.getTimezone() != null ? def.getTimezone() : "UTC")));
            def.setLastRunAt(now);
            def.setLastEnqueuedJobId(job.getId());
            def.setNextRunAt(next.toInstant());
            def.setUpdatedAt(now);
            scheduledJobRepository.save(def);
        }
    }

    // 3) Reclaim jobs whose worker lease expired (worker crashed mid-run).
    @Scheduled(fixedDelayString = "${scheduler.worker.heartbeat-timeout-ms:20000}")
    public void reclaimExpiredLeases() {
        int reclaimed = jobService.reclaimExpiredLeases();
        if (reclaimed > 0) log.warn("Reclaimed {} jobs from workers with expired leases", reclaimed);
    }

    // 4) Mark workers OFFLINE if they haven't heartbeat-ed recently.
    @Scheduled(fixedDelayString = "${scheduler.worker.heartbeat-timeout-ms:20000}")
    public void sweepDeadWorkers() {
        int offline = workerService.sweepDeadWorkers();
        if (offline > 0) log.warn("Marked {} workers OFFLINE (missed heartbeats)", offline);
    }
}
