package com.scheduler.dto.request;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
public record CreateQueueRequest(
        @NotBlank String name,
        int priority,
        @NotNull Integer concurrencyLimit,
        Long defaultRetryPolicyId,
        Integer rateLimitPerSec
) {}
