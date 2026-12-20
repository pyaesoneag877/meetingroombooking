package com.example.meetingroombooking.common;

import com.example.meetingroombooking.common.security.FixedWindowRateLimiter;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FixedWindowRateLimiterTest {

    private final AtomicLong clock = new AtomicLong(1_000);
    private final FixedWindowRateLimiter limiter =
            new FixedWindowRateLimiter(3, Duration.ofMinutes(1), clock::get);

    @Test
    void allowsTheLimit_thenRefuses() {
        assertTrue(limiter.tryAcquire("1.1.1.1"));
        assertTrue(limiter.tryAcquire("1.1.1.1"));
        assertTrue(limiter.tryAcquire("1.1.1.1"));
        assertFalse(limiter.tryAcquire("1.1.1.1"));
        assertFalse(limiter.tryAcquire("1.1.1.1"));
    }

    @Test
    void startsAgainWhenTheWindowHasPassed() {
        for (int i = 0; i < 3; i++) {
            limiter.tryAcquire("1.1.1.1");
        }
        assertFalse(limiter.tryAcquire("1.1.1.1"));

        clock.addAndGet(59_999);
        assertFalse(limiter.tryAcquire("1.1.1.1"));

        clock.addAndGet(1);
        assertTrue(limiter.tryAcquire("1.1.1.1"));
    }

    @Test
    void everyKeyHasItsOwnAllowance() {
        for (int i = 0; i < 3; i++) {
            limiter.tryAcquire("1.1.1.1");
        }
        assertFalse(limiter.tryAcquire("1.1.1.1"));
        assertTrue(limiter.tryAcquire("2.2.2.2"));
    }
}