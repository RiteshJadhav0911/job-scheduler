package com.scheduler.repository;

import com.scheduler.entity.JobLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface JobLogRepository extends JpaRepository<JobLog, Long> {
    List<JobLog> findByJobIdOrderByLoggedAtAsc(Long jobId);
}
