package com.ratelimiter.bucket;

import com.ratelimiter.core.RateLimitKey;
import com.ratelimiter.core.RateLimitPolicy;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TokenBucketRateLimiterTest {

    static final class MutableClock extends Clock {
        private Instant current;
        private final ZoneId zone;

        MutableClock(Instant start, ZoneId zone) {
            this.current = start;
            this.zone = zone;
        }

        void advance(Duration duration) {
            current = current.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(current, zone);
        }

        @Override
        public Instant instant() {
            return current;
        }
    }

    @Test
    void handlesColonsInKeyAndEvictsAfterTtl() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-18T14:00:00Z"), ZoneOffset.UTC);
        RateLimitPolicy policy = new RateLimitPolicy(5, 5, Duration.ofSeconds(10), Duration.ofSeconds(30));
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(k -> policy, clock);

        RateLimitKey colonKey = new RateLimitKey("ns:1", "client:a", "POST:/api/v1:orders");
        assertTrue(limiter.tryAcquire(colonKey).allowed());
        assertEquals(1, limiter.activeBucketCount());

        clock.advance(Duration.ofSeconds(31));
        assertEquals(1, limiter.evictExpired());
        assertEquals(0, limiter.activeBucketCount());
    }

    @Test
    void capsAllowedRequestsUnderContention() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-18T14:00:00Z"), ZoneOffset.UTC);
        long capacity = 25;
        RateLimitPolicy policy = new RateLimitPolicy(capacity, 1, Duration.ofHours(1), Duration.ofMinutes(5));
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(k -> policy, clock);
        RateLimitKey key = new RateLimitKey("api", "hot", "GET:/search");

        int threads = 16;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger allowed = new AtomicInteger();

        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                tasks.add(() -> {
                    ready.countDown();
                    assertTrue(start.await(5, TimeUnit.SECONDS));
                    for (int i = 0; i < 20; i++) {
                        if (limiter.tryAcquire(key).allowed()) {
                            allowed.incrementAndGet();
                        }
                    }
                    return null;
                });
            }
            List<Future<Void>> futures = new ArrayList<>();
            for (Callable<Void> task : tasks) {
                futures.add(pool.submit(task));
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            for (Future<Void> f : futures) {
                f.get(5, TimeUnit.SECONDS);
            }
        }
        assertEquals((int) capacity, allowed.get());
    }
}