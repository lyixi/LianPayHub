package com.lianpayhub.service.security;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Service;

@Service
public class NonceCacheService {
    private static final long CLEANUP_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(1);

    private final Map<String, Instant> nonceMap = new ConcurrentHashMap<>();
    private final AtomicLong nextCleanup = new AtomicLong(System.nanoTime());
    private final Clock clock;

    public NonceCacheService() {
        this(Clock.systemUTC());
    }

    NonceCacheService(Clock clock) {
        this.clock = clock;
    }

    public boolean markIfAbsent(String key, int ttlSeconds) {
        Instant now = clock.instant();
        cleanupIfDue(now);
        Instant expireAt = now.plusSeconds(ttlSeconds);
        Instant previous = nonceMap.putIfAbsent(key, expireAt);
        while (previous != null && previous.isBefore(now)) {
            if (nonceMap.replace(key, previous, expireAt)) return true;
            previous = nonceMap.putIfAbsent(key, expireAt);
        }
        return previous == null;
    }

    private void cleanupIfDue(Instant now) {
        long tick = System.nanoTime();
        long due = nextCleanup.get();
        if (tick - due < 0 || !nextCleanup.compareAndSet(due, tick + CLEANUP_INTERVAL_NANOS)) return;
        nonceMap.forEach((key, expiry) -> {
            if (expiry.isBefore(now)) nonceMap.remove(key, expiry);
        });
    }
}
