package com.scheduler.dto.request;
public record JobResultRequest(
        boolean success,
        String errorMessage,
        String stackTrace,
        Long durationMs
) {}
