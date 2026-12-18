package com.ratelimiter.cleanup;

import com.ratelimiter.core.RateLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class BucketEvictionTask implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(BucketEvictionTask.class);

    private final RateLimiter rateLimiter;
    private final ScheduledExecutorService scheduler;

    public BucketEvictionTask(RateLimiter rateLimiter) {
        this.rateLimiter = Objects.requireNonNull(rateLimiter);
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "rate-limiter-evictor");
            t.setDaemon(true);
            return t;
        });
    }

    public void start(long intervalSeconds) {
        scheduler.scheduleAtFixedRate(() -> {
            try {
                int removed = rateLimiter.evictExpired();
                if (removed > 0) {
                    log.debug("Evicted {} expired rate-limit entries", removed);
                }
            } catch (RuntimeException ex) {
                log.warn("Eviction pass failed", ex);
            }
        }, intervalSeconds, intervalSeconds, TimeUnit.SECONDS);
    }

    @Override
    public void close() {
        scheduler.shutdownNow();
    }
}