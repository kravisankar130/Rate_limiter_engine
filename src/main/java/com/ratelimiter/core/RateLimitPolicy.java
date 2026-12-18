package com.ratelimiter.core;

import java.time.Duration;
import java.util.Objects;

public record RateLimitPolicy(
        long capacity,
        long refillTokens,
        Duration refillPeriod,
        Duration idleTtl
) {
    public RateLimitPolicy {
        if (capacity <= 0) throw new IllegalArgumentException("capacity must be > 0");
        if (refillTokens <= 0) throw new IllegalArgumentException("refillTokens must be > 0");
        Objects.requireNonNull(refillPeriod, "refillPeriod must not be null");
        if (refillPeriod.isZero() || refillPeriod.isNegative()) {
            throw new IllegalArgumentException("refillPeriod must be positive");
        }
        Objects.requireNonNull(idleTtl, "idleTtl must not be null");
        if (idleTtl.isZero() || idleTtl.isNegative()) {
            throw new IllegalArgumentException("idleTtl must be positive");
        }
    }
}