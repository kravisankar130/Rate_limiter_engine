package com.ratelimiter.window;

import com.ratelimiter.core.RateLimitKey;
import com.ratelimiter.core.RateLimitPolicy;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlidingWindowRateLimiterTest {

    @Test
    void throttlesAcrossWindowBoundary() {
        Instant start = Instant.ofEpochMilli(1_000_000L);
        Clock fixedClock = Clock.fixed(start, ZoneOffset.UTC);
        RateLimitPolicy policy = new RateLimitPolicy(2, 2, Duration.ofSeconds(10), Duration.ofMinutes(5));
        SlidingWindowRateLimiter limiter = new SlidingWindowRateLimiter(k -> policy, fixedClock);
        RateLimitKey key = new RateLimitKey("api", "user-1", "GET:/data");

        assertTrue(limiter.tryAcquire(key).allowed());
        assertTrue(limiter.tryAcquire(key).allowed());
        assertFalse(limiter.tryAcquire(key).allowed());
        assertEquals(0, limiter.evictExpired());
    }
}