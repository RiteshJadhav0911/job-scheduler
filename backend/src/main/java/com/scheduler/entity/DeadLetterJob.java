package com.scheduler.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "dead_letter_jobs")
public class DeadLetterJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "original_job_id", nullable = false)
    private Long originalJobId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "queue_id", nullable = false)
    private Queue queue;

    @Column(nullable = false, length = 150)
    private String handler;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json")
    private String payload;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "final_error", columnDefinition = "TEXT")
    private String finalError;

    @Column(name = "moved_at", nullable = false)
    private Instant movedAt;

    @Column(nullable = false)
    private boolean reprocessed = false;

    @Column(name = "reprocessed_job_id")
    private Long reprocessedJobId;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getOriginalJobId() { return originalJobId; }
    public void setOriginalJobId(Long originalJobId) { this.originalJobId = originalJobId; }
    public Queue getQueue() { return queue; }
    public void setQueue(Queue queue) { this.queue = queue; }
    public String getHandler() { return handler; }
    public void setHandler(String handler) { this.handler = handler; }
    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }
    public int getAttemptCount() { return attemptCount; }
    public void setAttemptCount(int attemptCount) { this.attemptCount = attemptCount; }
    public String getFinalError() { return finalError; }
    public void setFinalError(String finalError) { this.finalError = finalError; }
    public Instant getMovedAt() { return movedAt; }
    public void setMovedAt(Instant movedAt) { this.movedAt = movedAt; }
    public boolean isReprocessed() { return reprocessed; }
    public void setReprocessed(boolean reprocessed) { this.reprocessed = reprocessed; }
    public Long getReprocessedJobId() { return reprocessedJobId; }
    public void setReprocessedJobId(Long reprocessedJobId) { this.reprocessedJobId = reprocessedJobId; }
}
