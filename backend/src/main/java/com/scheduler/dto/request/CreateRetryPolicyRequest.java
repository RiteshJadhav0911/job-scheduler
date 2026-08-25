package com.scheduler.dto.request;
import jakarta.validation.constraints.NotBlank;
public record CreateRetryPolicyRequest(
        @NotBlank String name,
        String strategy,       // FIXED | LINEAR | EXPONENTIAL
        Integer maxAttempts,
        Long baseDelayMs,
        Long maxDelayMs,
        Boolean jitter
) {}
