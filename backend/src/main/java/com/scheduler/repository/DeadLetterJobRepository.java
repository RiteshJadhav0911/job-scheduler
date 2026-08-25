package com.scheduler.repository;

import com.scheduler.entity.DeadLetterJob;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DeadLetterJobRepository extends JpaRepository<DeadLetterJob, Long> {
    List<DeadLetterJob> findByQueueId(Long queueId);
}
