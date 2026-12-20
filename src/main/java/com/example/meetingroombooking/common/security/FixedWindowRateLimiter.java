package com.example.meetingroombooking.common.security;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;

/** At most {@code limit} calls per key in each time window. In memory, so each server counts for itself. */
public class FixedWindowRateLimiter {

    private static final int MAX_TRACKED_KEYS = 10_000;

    private record Window(long startedAt, int count) {
    }

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final int limit;
    private final long windowMillis;
    private final LongSupplier clock;

    public FixedWindowRateLimiter(int limit, Duration window, LongSupplier clock) {
        this.limit = limit;
        this.windowMillis = window.toMillis();
        this.clock = clock;
    }

    public boolean tryAcquire(String key) {
        long now = clock.getAsLong();
        AtomicBoolean allowed = new AtomicBoolean();
        windows.compute(key, (ignored, current) -> {
            if (current == null || now - current.startedAt() >= windowMillis) {
                allowed.set(true);
                return new Window(now, 1);
            }
            if (current.count() < limit) {
                allowed.set(true);
                return new Window(current.startedAt(), current.count() + 1);
            }
            allowed.set(false);
            return current;
        });
        if (windows.size() > MAX_TRACKED_KEYS) {
            windows.values().removeIf(window -> now - window.startedAt() >= windowMillis);
        }
        return allowed.get();
    }
}