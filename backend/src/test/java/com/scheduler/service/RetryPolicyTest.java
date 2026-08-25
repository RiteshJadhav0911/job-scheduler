package com.scheduler.service;

import com.scheduler.entity.RetryPolicy;
import com.scheduler.entity.enums.RetryStrategy;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RetryPolicyTest {

    private RetryPolicy policy(RetryStrategy strategy) {
        RetryPolicy p = new RetryPolicy();
        p.setStrategy(strategy);
        p.setBaseDelayMs(1000);
        p.setMaxDelayMs(60000);
        p.setJitter(false); // deterministic for assertions
        return p;
    }

    @Test
    void fixedStrategyAlwaysReturnsBaseDelay() {
        RetryPolicy p = policy(RetryStrategy.FIXED);
        assertEquals(1000, p.computeDelayMs(2));
        assertEquals(1000, p.computeDelayMs(3));
        assertEquals(1000, p.computeDelayMs(5));
    }

    @Test
    void linearStrategyGrowsByAttemptNumber() {
        RetryPolicy p = policy(RetryStrategy.LINEAR);
        assertEquals(1000, p.computeDelayMs(2));  // n=1 -> base*1
        assertEquals(2000, p.computeDelayMs(3));  // n=2 -> base*2
        assertEquals(3000, p.computeDelayMs(4));  // n=3 -> base*3
    }

    @Test
    void exponentialStrategyDoublesEachAttempt() {
        RetryPolicy p = policy(RetryStrategy.EXPONENTIAL);
        assertEquals(1000, p.computeDelayMs(2));  // base * 2^0
        assertEquals(2000, p.computeDelayMs(3));  // base * 2^1
        assertEquals(4000, p.computeDelayMs(4));  // base * 2^2
        assertEquals(8000, p.computeDelayMs(5));  // base * 2^3
    }

    @Test
    void delayIsCappedAtMaxDelay() {
        RetryPolicy p = policy(RetryStrategy.EXPONENTIAL);
        p.setMaxDelayMs(3000);
        assertEquals(3000, p.computeDelayMs(6)); // would be 16000 uncapped
    }

    @Test
    void jitterKeepsDelayWithinExpectedBand() {
        RetryPolicy p = policy(RetryStrategy.FIXED);
        p.setJitter(true);
        for (int i = 0; i < 50; i++) {
            long delay = p.computeDelayMs(2);
            org.junit.jupiter.api.Assertions.assertTrue(delay >= 500 && delay <= 1000,
                    "delay " + delay + " outside expected 50%-100% jitter band");
        }
    }
}
