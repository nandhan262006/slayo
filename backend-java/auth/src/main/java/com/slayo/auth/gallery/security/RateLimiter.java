package com.slayo.auth.gallery.security;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Simple in-memory rate limiter, ported from chiyachara's {@code lib/rate-limit.ts}.
 * Tracks attempts by key and blocks when the limit is exceeded for the window.
 */
@Component
public class RateLimiter {

    private record Entry(int count, long resetAt) {
    }

    private final Map<String, Entry> store = new ConcurrentHashMap<>();
    private final AtomicLong calls = new AtomicLong();

    public boolean check(String key, int maxAttempts, long windowMs) {
        long now = System.currentTimeMillis();
        // Drop expired keys now and then so the map cannot grow without limit.
        if (calls.incrementAndGet() % 1024 == 0) {
            store.entrySet().removeIf(e -> e.getValue().resetAt() < now);
        }
        Entry entry = store.get(key);

        if (entry == null || now > entry.resetAt()) {
            store.put(key, new Entry(1, now + windowMs));
            return true;
        }
        if (entry.count() >= maxAttempts) {
            return false;
        }
        store.put(key, new Entry(entry.count() + 1, entry.resetAt()));
        return true;
    }
}
