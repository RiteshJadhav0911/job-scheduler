package com.scheduler.repository;

import com.scheduler.entity.RetryPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface RetryPolicyRepository extends JpaRepository<RetryPolicy, Long> {
    List<RetryPolicy> findByProjectId(Long projectId);
}
