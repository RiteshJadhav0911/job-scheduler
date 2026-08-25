package com.scheduler.worker;

import com.scheduler.entity.Job;
import com.scheduler.entity.Queue;
import com.scheduler.entity.Worker;
import com.scheduler.entity.enums.JobStatus;
import com.scheduler.entity.enums.QueueStatus;
import com.scheduler.entity.enums.WorkerStatus;
import com.scheduler.repository.JobRepository;
import com.scheduler.repository.QueueRepository;
import com.scheduler.repository.WorkerRepository;
import com.scheduler.service.JobService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Semaphore;

/**
 * In-process worker pool: an embeddable, always-on "default worker" so the platform
 * executes jobs without requiring an external worker process to be deployed separately.
 * It participates in exactly the same claim/lease/retry pipeline that a remote worker
 * hitting POST /api/workers/{id}/claim would use (see WorkerController) — there is no
 * special-cased code path here, which is what makes horizontal scaling by adding more
 * workers (in-process or remote) safe.
 */
@Component
public class WorkerPoolManager {

    private static final Logger log = LoggerFactory.getLogger(WorkerPoolManager.class);

    private final JobService jobService;
    private final QueueRepository queueRepository;
    private final WorkerRepository workerRepository;
    private final JobRepository jobRepository;
    private final HandlerRegistry handlerRegistry;
    private final ExecutorService jobExecutionPool;
    private final int concurrency;

    private Worker self;
    private Semaphore capacity;

    public WorkerPoolManager(JobService jobService, QueueRepository queueRepository,
                              WorkerRepository workerRepository, JobRepository jobRepository,
                              HandlerRegistry handlerRegistry, ExecutorService jobExecutionPool,
                              @Value("${scheduler.worker.default-concurrency:4}") int concurrency) {
        this.jobService = jobService;
        this.queueRepository = queueRepository;
        this.workerRepository = workerRepository;
        this.jobRepository = jobRepository;
        this.handlerRegistry = handlerRegistry;
        this.jobExecutionPool = jobExecutionPool;
        this.concurrency = concurrency;
        this.capacity = new Semaphore(concurrency);
    }

    @PostConstruct
    public void registerSelf() {
        // Embedded worker registers under a fixed key so restarts reuse the same identity
        // rather than accumulating ghost rows.
        Worker w = workerRepository.findByWorkerKey("embedded-default-worker").orElseGet(Worker::new);
        Instant now = Instant.now();
        w.setWorkerKey("embedded-default-worker");
        w.setHostname("in-process");
        w.setConcurrency(concurrency);
        w.setStatus(WorkerStatus.ONLINE);
        w.setStartedAt(now);
        w.setLastSeenAt(now);
        if (w.getCreatedAt() == null) w.setCreatedAt(now);
        this.self = workerRepository.save(w);
        log.info("Embedded worker registered (id={}, concurrency={})", self.getId(), concurrency);
    }

    // Poll every ACTIVE queue for claimable work whenever this worker has spare capacity.
    @Scheduled(fixedDelayString = "${scheduler.worker.poll-interval-ms:1000}")
    public void pollAndDispatch() {
        if (self == null || capacity.availablePermits() == 0) return;

        List<Queue> activeQueues = queueRepository.findAll().stream()
                .filter(q -> q.getStatus() == QueueStatus.ACTIVE)
                .sorted((a, b) -> Integer.compare(a.getPriority(), b.getPriority()))
                .toList();

        for (Queue queue : activeQueues) {
            if (capacity.availablePermits() == 0) break;
            if (!queueHasCapacity(queue)) continue;

            jobService.claimNext(queue.getId(), self.getId()).ifPresent(this::executeAsync);
        }

        // heartbeat
        self.setLastSeenAt(Instant.now());
        self.setCurrentLoad(concurrency - capacity.availablePermits());
        workerRepository.save(self);
    }

    private boolean queueHasCapacity(Queue queue) {
        long inFlight = jobRepository.countByQueueIdAndStatus(queue.getId(), JobStatus.CLAIMED)
                + jobRepository.countByQueueIdAndStatus(queue.getId(), JobStatus.RUNNING);
        return inFlight < queue.getConcurrencyLimit();
    }

    private void executeAsync(Job job) {
        try {
            capacity.acquire();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        jobExecutionPool.submit(() -> {
            long start = System.currentTimeMillis();
            try {
                JobHandler handler = handlerRegistry.get(job.getHandler());
                if (handler == null) {
                    throw new IllegalStateException("No handler registered for '" + job.getHandler() + "'");
                }
                handler.handle(job.getPayload());
                jobService.complete(job.getId(), System.currentTimeMillis() - start);
            } catch (Exception ex) {
                jobService.fail(job.getId(), ex.getMessage(), stackTraceOf(ex), System.currentTimeMillis() - start);
            } finally {
                capacity.release();
            }
        });
    }

    private String stackTraceOf(Exception ex) {
        java.io.StringWriter sw = new java.io.StringWriter();
        ex.printStackTrace(new java.io.PrintWriter(sw));
        return sw.toString();
    }
}
