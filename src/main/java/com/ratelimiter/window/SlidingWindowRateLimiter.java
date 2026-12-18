package com.ratelimiter.window;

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

public final class SlidingWindowRateLimiter implements RateLimiter {

    private record WindowState(long windowIndex, long prevCount, long currCount, long lastAccessMillis) {}

    private final ConcurrentHashMap<RateLimitKey, AtomicReference<WindowState>> windows = new ConcurrentHashMap<>();
    private final PolicyResolver policyResolver;
    private final Clock clock;

    public SlidingWindowRateLimiter(PolicyResolver policyResolver, Clock clock) {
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
        long windowMillis = Math.max(1L, policy.refillPeriod().toMillis());
        long nowMillis = clock.millis();
        long currentIndex = nowMillis / windowMillis;
        long elapsedInWindow = nowMillis % windowMillis;
        double prevWeight = 1.0 - ((double) elapsedInWindow / windowMillis);
        long resetEpochMillis = (currentIndex + 1) * windowMillis;

        AtomicReference<WindowState> ref = windows.computeIfAbsent(
                key, k -> new AtomicReference<>(new WindowState(currentIndex, 0L, 0L, nowMillis))
        );

        while (true) {
            WindowState current = ref.get();
            long prevCount;
            long currCount;

            if (current.windowIndex() == currentIndex) {
                prevCount = current.prevCount();
                currCount = current.currCount();
            } else if (current.windowIndex() == currentIndex - 1) {
                prevCount = current.currCount();
                currCount = 0L;
            } else {
                prevCount = 0L;
                currCount = 0L;
            }

            double estimated = prevCount * prevWeight + currCount;
            if (estimated + permits <= policy.capacity()) {
                WindowState next = new WindowState(currentIndex, prevCount, currCount + permits, nowMillis);
                if (ref.compareAndSet(current, next)) {
                    long remaining = (long) Math.floor(policy.capacity() - (estimated + permits));
                    return RateLimitDecision.allow(remaining, resetEpochMillis);
                }
            } else {
                WindowState next = new WindowState(currentIndex, prevCount, currCount, nowMillis);
                if (ref.compareAndSet(current, next)) {
                    long remaining = (long) Math.floor(Math.max(0.0, policy.capacity() - estimated));
                    long retryAfter = Math.max(1L, resetEpochMillis - nowMillis);
                    return RateLimitDecision.deny(remaining, retryAfter, resetEpochMillis);
                }
            }
        }
    }

    @Override
    public int evictExpired() {
        long nowMillis = clock.millis();
        int evicted = 0;

        for (var entry : windows.entrySet()) {
            RateLimitKey key = entry.getKey();
            AtomicReference<WindowState> ref = entry.getValue();
            WindowState state = ref.get();
            RateLimitPolicy policy = policyResolver.resolve(key);
            long ttlMillis = policy != null ? policy.idleTtl().toMillis() : Duration.ofMinutes(5).toMillis();

            if (state != null && (nowMillis - state.lastAccessMillis()) > ttlMillis) {
                if (windows.remove(key, ref)) {
                    evicted++;
                }
            }
        }
        return evicted;
    }
}