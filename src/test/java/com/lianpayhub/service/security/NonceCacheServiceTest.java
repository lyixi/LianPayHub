package com.lianpayhub.service.security;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NonceCacheServiceTest {
    @Test
    void registrationRemainsAtomicBeforeAndAfterExpiry() throws Exception {
        Clock clock = mock(Clock.class);
        Instant start = Instant.parse("2026-01-01T00:00:00Z");
        AtomicReference<Instant> time = new AtomicReference<>(start);
        when(clock.instant()).thenAnswer(call -> time.get());
        NonceCacheService nonces = new NonceCacheService(clock);
        assertEquals(1, registerTogether(nonces, 1));
        assertFalse(nonces.markIfAbsent("test-app:nonce", 30));
        time.set(start.plusSeconds(1));
        assertFalse(nonces.markIfAbsent("test-app:nonce", 30));
        time.set(start.plusSeconds(1).plusNanos(1));
        assertEquals(1, registerTogether(nonces, 30));
        assertFalse(nonces.markIfAbsent("test-app:nonce", 30));
        assertTrue(nonces.markIfAbsent("another-app:nonce", 30));
    }

    private int registerTogether(NonceCacheService nonces, int ttl) throws Exception {
        ExecutorService workers = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        try {
            for (int i = 0; i < 8; i++) {
                results.add(workers.submit(() -> {
                    start.await();
                    return nonces.markIfAbsent("test-app:nonce", ttl);
                }));
            }
            start.countDown();
            int accepted = 0;
            for (Future<Boolean> result : results) {
                if (result.get(5, TimeUnit.SECONDS)) accepted++;
            }
            return accepted;
        } finally {
            workers.shutdownNow();
        }
    }
}
