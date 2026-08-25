package com.scheduler.service;

import com.scheduler.dto.request.WorkerRegisterRequest;
import com.scheduler.entity.Project;
import com.scheduler.entity.Worker;
import com.scheduler.entity.WorkerHeartbeat;
import com.scheduler.entity.enums.WorkerStatus;
import com.scheduler.exception.ApiException;
import com.scheduler.repository.JobRepository;
import com.scheduler.repository.WorkerHeartbeatRepository;
import com.scheduler.repository.WorkerRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class WorkerService {

    private final WorkerRepository workerRepository;
    private final WorkerHeartbeatRepository heartbeatRepository;
    private final JobRepository jobRepository;
    private static final long HEARTBEAT_TIMEOUT_SECONDS = 20;

    public WorkerService(WorkerRepository workerRepository, WorkerHeartbeatRepository heartbeatRepository,
                          JobRepository jobRepository) {
        this.workerRepository = workerRepository;
        this.heartbeatRepository = heartbeatRepository;
        this.jobRepository = jobRepository;
    }

    @Transactional
    public Worker registerOrReconnect(Project project, WorkerRegisterRequest req) {
        Worker worker = workerRepository.findByWorkerKey(req.workerKey()).orElseGet(Worker::new);
        Instant now = Instant.now();
        if (worker.getId() == null) {
            worker.setCreatedAt(now);
        }
        worker.setProject(project);
        worker.setWorkerKey(req.workerKey());
        worker.setHostname(req.hostname());
        worker.setConcurrency(req.concurrency() != null ? req.concurrency() : 4);
        worker.setQueuesSubscribed(req.queuesSubscribed());
        worker.setStatus(WorkerStatus.ONLINE);
        worker.setStartedAt(now);
        worker.setLastSeenAt(now);
        return workerRepository.save(worker);
    }

    @Transactional
    public void heartbeat(Long workerId, int currentLoad, BigDecimal cpuPercent, Integer memoryMb) {
        Worker worker = workerRepository.findById(workerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Worker not found"));
        Instant now = Instant.now();
        worker.setLastSeenAt(now);
        worker.setCurrentLoad(currentLoad);
        worker.setStatus(WorkerStatus.ONLINE);
        workerRepository.save(worker);

        WorkerHeartbeat hb = new WorkerHeartbeat();
        hb.setWorker(worker);
        hb.setReportedAt(now);
        hb.setCurrentLoad(currentLoad);
        hb.setCpuPercent(cpuPercent);
        hb.setMemoryMb(memoryMb);
        heartbeatRepository.save(hb);
    }

    public List<Worker> listForProject(Long projectId) {
        return workerRepository.findVisibleToProject(projectId);
    }

    /** Called periodically: any worker that hasn't heartbeat-ed recently is marked OFFLINE.
     *  Their in-flight jobs are separately reclaimed via lock_expires_at in JobService. */
    @Transactional
    public int sweepDeadWorkers() {
        Instant cutoff = Instant.now().minus(HEARTBEAT_TIMEOUT_SECONDS, ChronoUnit.SECONDS);
        List<Worker> dead = workerRepository.findByLastSeenAtBeforeAndStatusNot(cutoff, WorkerStatus.OFFLINE);
        for (Worker w : dead) {
            w.setStatus(WorkerStatus.OFFLINE);
            w.setCurrentLoad(0);
            workerRepository.save(w);
        }
        return dead.size();
    }
}
