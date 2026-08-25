package com.scheduler.dto.request;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateJobRequest(
        @NotNull Long queueId,
        @NotBlank String jobType,        // IMMEDIATE | DELAYED | SCHEDULED | RECURRING | BATCH
        @NotBlank String handler,
        String payload,                  // raw JSON string
        Integer priority,
        Long retryPolicyId,
        Integer maxAttempts,
        String idempotencyKey,
        Long delayMs,                    // for DELAYED
        String runAt,                    // ISO-8601, for SCHEDULED
        String cronExpression,           // for RECURRING (creates a ScheduledJob definition)
        java.util.List<String> batchPayloads   // for BATCH: one child job per payload
) {}
