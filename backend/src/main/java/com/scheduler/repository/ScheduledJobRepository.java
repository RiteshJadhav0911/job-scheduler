package com.scheduler.repository;

import com.scheduler.entity.ScheduledJob;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;

public interface ScheduledJobRepository extends JpaRepository<ScheduledJob, Long> {
    List<ScheduledJob> findByActiveTrueAndNextRunAtLessThanEqual(Instant now);
}
