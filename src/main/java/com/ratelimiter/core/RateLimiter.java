package com.ratelimiter.core;

public interface RateLimiter {
    RateLimitDecision tryAcquire(RateLimitKey key);

    default RateLimitDecision tryAcquire(RateLimitKey key, long permits) {
        throw new UnsupportedOperationException("Multi-permit acquisition not supported");
    }

    int evictExpired();
}