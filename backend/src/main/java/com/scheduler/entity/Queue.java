package com.scheduler.entity;

import com.scheduler.entity.enums.QueueStatus;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "queues")
public class Queue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QueueStatus status = QueueStatus.ACTIVE;

    @Column(nullable = false)
    private int priority = 5;

    @Column(name = "concurrency_limit", nullable = false)
    private int concurrencyLimit = 5;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_retry_policy_id")
    private RetryPolicy defaultRetryPolicy;

    @Column(name = "rate_limit_per_sec")
    private Integer rateLimitPerSec;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Project getProject() { return project; }
    public void setProject(Project project) { this.project = project; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public QueueStatus getStatus() { return status; }
    public void setStatus(QueueStatus status) { this.status = status; }
    public int getPriority() { return priority; }
    public void setPriority(int priority) { this.priority = priority; }
    public int getConcurrencyLimit() { return concurrencyLimit; }
    public void setConcurrencyLimit(int concurrencyLimit) { this.concurrencyLimit = concurrencyLimit; }
    public RetryPolicy getDefaultRetryPolicy() { return defaultRetryPolicy; }
    public void setDefaultRetryPolicy(RetryPolicy defaultRetryPolicy) { this.defaultRetryPolicy = defaultRetryPolicy; }
    public Integer getRateLimitPerSec() { return rateLimitPerSec; }
    public void setRateLimitPerSec(Integer rateLimitPerSec) { this.rateLimitPerSec = rateLimitPerSec; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
