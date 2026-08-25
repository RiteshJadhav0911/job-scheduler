package com.scheduler.repository;

import com.scheduler.entity.Worker;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface WorkerRepository extends JpaRepository<Worker, Long> {
    Optional<Worker> findByWorkerKey(String workerKey);

    List<Worker> findByProjectId(Long projectId);

    // A project's Workers view should also show global workers (project_id IS NULL) —
    // e.g. the embedded in-process worker, which polls every project's active queues
    // rather than belonging to one project.
    @Query("SELECT w FROM Worker w WHERE w.project.id = :projectId OR w.project IS NULL")
    List<Worker> findVisibleToProject(@Param("projectId") Long projectId);

    // Workers whose last heartbeat is older than the cutoff are considered dead; used to
    // reclaim their in-flight jobs and flip their status to OFFLINE.
    List<Worker> findByLastSeenAtBeforeAndStatusNot(Instant cutoff, com.scheduler.entity.enums.WorkerStatus status);
}

