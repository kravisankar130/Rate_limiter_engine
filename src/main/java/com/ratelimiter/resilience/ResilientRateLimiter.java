package com.ratelimiter.resilience;

import com.ratelimiter.core.RateLimitDecision;
import com.ratelimiter.core.RateLimitKey;
import com.ratelimiter.core.RateLimiter;

import java.time.Clock;
import java.util.Objects;

public final class ResilientRateLimiter implements RateLimiter {

    private final RateLimiter delegate;
    private final FailureMode failureMode;
    private final Clock clock;

    public ResilientRateLimiter(RateLimiter delegate, FailureMode failureMode, Clock clock) {
        this.delegate = Objects.requireNonNull(delegate);
        this.failureMode = Objects.requireNonNull(failureMode);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public RateLimitDecision tryAcquire(RateLimitKey key) {
        return tryAcquire(key, 1L);
    }

    @Override
    public RateLimitDecision tryAcquire(RateLimitKey key, long permits) {
        try {
            return delegate.tryAcquire(key, permits);
        } catch (RuntimeException ex) {
            long now = clock.millis();
            if (failureMode == FailureMode.FAIL_OPEN) {
                return RateLimitDecision.allow(0L, now + 1000L);
            }
            return RateLimitDecision.deny(0L, 1000L, now + 1000L);
        }
    }

    @Override
    public int evictExpired() {
        return delegate.evictExpired();
    }
}