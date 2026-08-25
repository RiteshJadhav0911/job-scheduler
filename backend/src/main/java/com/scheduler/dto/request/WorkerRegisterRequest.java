package com.scheduler.dto.request;
import jakarta.validation.constraints.NotBlank;

public record WorkerRegisterRequest(
        @NotBlank String workerKey,
        String hostname,
        Integer concurrency,
        String queuesSubscribed
) {}
