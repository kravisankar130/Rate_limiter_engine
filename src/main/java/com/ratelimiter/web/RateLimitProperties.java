package com.ratelimiter.web;

import com.ratelimiter.resilience.FailureMode;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "rate-limiter")
public record RateLimitProperties(
        String strategy,
        FailureMode failureMode,
        long defaultCapacity,
        long defaultRefillTokens,
        long defaultWindowSeconds,
        long idleTtlSeconds,
        long evictionIntervalSeconds
) {}