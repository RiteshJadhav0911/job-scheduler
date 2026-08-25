package com.scheduler.worker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Reference handlers so the platform is runnable out of the box. Real deployments register
 * their own JobHandler beans (e.g. "send_email", "generate_report", "sync_crm") — the
 * dispatcher is handler-agnostic, it just needs a name -> JobHandler mapping.
 */
public class SampleHandlers {

    @Component
    public static class NoopHandler implements JobHandler {
        private static final Logger log = LoggerFactory.getLogger(NoopHandler.class);
        @Override public String name() { return "noop"; }
        @Override public void handle(String payloadJson) {
            log.info("noop handler executed with payload={}", payloadJson);
        }
    }

    @Component
    public static class UnreliableHandler implements JobHandler {
        // Demonstrates the retry pipeline: fails ~50% of the time.
        @Override public String name() { return "flaky_demo"; }
        @Override public void handle(String payloadJson) throws Exception {
            if (Math.random() < 0.5) {
                throw new RuntimeException("Simulated transient failure for payload=" + payloadJson);
            }
        }
    }
}
