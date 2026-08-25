package com.scheduler.repository;

import com.scheduler.entity.Queue;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface QueueRepository extends JpaRepository<Queue, Long> {
    List<Queue> findByProjectId(Long projectId);
    Optional<Queue> findByProjectIdAndName(Long projectId, String name);
}
