package com.scheduler.dto.response;
public record ClaimedJobResponse(
        Long jobId, String handler, String payload, int attemptNumber, int maxAttempts, Long queueId
) {}
