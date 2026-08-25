package com.scheduler.dto.response;

public record QueueStatsResponse(
        Long queueId, String name, String status,
        long queued, long scheduled, long claimed, long running,
        long completed, long failed, long deadLettered
) {}
