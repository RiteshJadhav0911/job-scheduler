package com.scheduler.entity;

import com.scheduler.entity.enums.RetryStrategy;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "retry_policies")
public class RetryPolicy {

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
    private RetryStrategy strategy = RetryStrategy.EXPONENTIAL;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts = 3;

    @Column(name = "base_delay_ms", nullable = false)
    private long baseDelayMs = 2000;

    @Column(name = "max_delay_ms", nullable = false)
    private long maxDelayMs = 300000;

    @Column(nullable = false)
    private boolean jitter = true;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Project getProject() { return project; }
    public void setProject(Project project) { this.project = project; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public RetryStrategy getStrategy() { return strategy; }
    public void setStrategy(RetryStrategy strategy) { this.strategy = strategy; }
    public int getMaxAttempts() { return maxAttempts; }
    public void setMaxAttempts(int maxAttempts) { this.maxAttempts = maxAttempts; }
    public long getBaseDelayMs() { return baseDelayMs; }
    public void setBaseDelayMs(long baseDelayMs) { this.baseDelayMs = baseDelayMs; }
    public long getMaxDelayMs() { return maxDelayMs; }
    public void setMaxDelayMs(long maxDelayMs) { this.maxDelayMs = maxDelayMs; }
    public boolean isJitter() { return jitter; }
    public void setJitter(boolean jitter) { this.jitter = jitter; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    /**
     * Computes the delay before the given attempt number (1-indexed: the attempt about to be made).
     * attemptNumber = 2 means "this is the delay before retry #1 after the first failure".
     */
    public long computeDelayMs(int attemptNumber) {
        long delay;
        int n = Math.max(0, attemptNumber - 1);
        switch (strategy) {
            case FIXED -> delay = baseDelayMs;
            case LINEAR -> delay = baseDelayMs * n;
            case EXPONENTIAL -> delay = (long) (baseDelayMs * Math.pow(2, n - 1 >= 0 ? n - 1 : 0));
            default -> delay = baseDelayMs;
        }
        delay = Math.min(delay, maxDelayMs);
        if (jitter) {
            double jitterFactor = 0.5 + Math.random() * 0.5; // 50%-100% of computed delay
            delay = (long) (delay * jitterFactor);
        }
        return Math.max(delay, 0);
    }
}
