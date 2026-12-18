package com.ratelimiter.bucket;

import com.ratelimiter.core.PolicyResolver;
import com.ratelimiter.core.RateLimitDecision;
import com.ratelimiter.core.RateLimitKey;
import com.ratelimiter.core.RateLimitPolicy;
import com.ratelimiter.core.RateLimiter;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

public final class TokenBucketRateLimiter implements RateLimiter {

    private record BucketState(double tokens, long lastRefillNanos, long lastAccessNanos) {}

    private static final class BucketEntry {
        final RateLimitKey key;
        final AtomicReference<BucketState> state;

        BucketEntry(RateLimitKey key, BucketState initial) {
            this.key = key;
            this.state = new AtomicReference<>(initial);
        }
    }

    private final ConcurrentHashMap<RateLimitKey, BucketEntry> buckets = new ConcurrentHashMap<>();
    private final PolicyResolver policyResolver;
    private final Clock clock;

    public TokenBucketRateLimiter(PolicyResolver policyResolver, Clock clock) {
        this.policyResolver = Objects.requireNonNull(policyResolver);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public RateLimitDecision tryAcquire(RateLimitKey key) {
        return tryAcquire(key, 1L);
    }

    @Override
    public RateLimitDecision tryAcquire(RateLimitKey key, long permits) {
        Objects.requireNonNull(key);
        if (permits <= 0) throw new IllegalArgumentException("permits must be > 0");

        RateLimitPolicy policy = Objects.requireNonNull(policyResolver.resolve(key));
        long nowNanos = clock.instant().toEpochMilli() * 1_000_000L;
        long idleTtlNanos = policy.idleTtl().toNanos();
        double tokensPerSecond = (double) policy.refillTokens()
                / (policy.refillPeriod().toNanos() / 1_000_000_000.0);

        BucketEntry entry = buckets.compute(key, (k, existing) -> {
            if (existing == null) {
                return new BucketEntry(k, new BucketState(policy.capacity(), nowNanos, nowNanos));
            }
            BucketState current = existing.state.get();
            if (current != null && (nowNanos - current.lastAccessNanos()) > idleTtlNanos) {
                existing.state.set(new BucketState(policy.capacity(), nowNanos, nowNanos));
            }
            return existing;
        });

        while (true) {
            BucketState current = entry.state.get();
            long elapsedNanos = Math.max(0L, nowNanos - current.lastRefillNanos());
            double refilled = Math.min(
                    (double) policy.capacity(),
                    current.tokens() + (elapsedNanos / 1_000_000_000.0) * tokensPerSecond
            );

            long nowMillis = clock.millis();
            long resetEpochMillis = nowMillis
                    + (long) Math.ceil((Math.max(0.0, policy.capacity() - refilled) / tokensPerSecond) * 1000.0);

            if (refilled >= permits) {
                double remaining = refilled - permits;
                BucketState next = new BucketState(remaining, nowNanos, nowNanos);
                if (entry.state.compareAndSet(current, next)) {
                    return RateLimitDecision.allow((long) Math.floor(remaining), resetEpochMillis);
                }
            } else {
                BucketState next = new BucketState(refilled, nowNanos, nowNanos);
                if (entry.state.compareAndSet(current, next)) {
                    long retryAfter = (long) Math.ceil(((permits - refilled) / tokensPerSecond) * 1000.0);
                    return RateLimitDecision.deny((long) Math.floor(refilled), retryAfter, resetEpochMillis);
                }
            }
        }
    }

    @Override
    public int evictExpired() {
        long nowNanos = clock.instant().toEpochMilli() * 1_000_000L;
        int evicted = 0;

        for (var mapEntry : buckets.entrySet()) {
            RateLimitKey key = mapEntry.getKey();
            BucketEntry entry = mapEntry.getValue();
            BucketState state = entry.state.get();
            RateLimitPolicy policy = policyResolver.resolve(key);
            long ttlNanos = policy != null ? policy.idleTtl().toNanos() : Duration.ofMinutes(5).toNanos();

            if (state != null && (nowNanos - state.lastAccessNanos()) > ttlNanos) {
                if (buckets.remove(key, entry)) {
                    evicted++;
                }
            }
        }
        return evicted;
    }

    public int activeBucketCount() {
        return buckets.size();
    }
}