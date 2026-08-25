package com.scheduler.worker;

/**
 * Implement this and register as a Spring bean to make a job "handler" name executable.
 * The dispatcher looks handlers up by Job.handler at execution time via HandlerRegistry.
 */
public interface JobHandler {
    /** Logical name jobs reference in their `handler` field, e.g. "send_email". */
    String name();

    /** Execute the job. Throw any exception to trigger the retry/DLQ pipeline. */
    void handle(String payloadJson) throws Exception;
}
