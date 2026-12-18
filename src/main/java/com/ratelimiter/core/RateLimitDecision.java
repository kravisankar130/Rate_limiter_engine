package com.ratelimiter.core;

public record RateLimitDecision(
        boolean allowed,
        long remainingTokens,
        long retryAfterMillis,
        long resetEpochMillis
) {
    public static RateLimitDecision allow(long remainingTokens, long resetEpochMillis) {
        return new RateLimitDecision(true, Math.max(0L, remainingTokens), 0L, resetEpochMillis);
    }

    public static RateLimitDecision deny(long remainingTokens, long retryAfterMillis, long resetEpochMillis) {
        return new RateLimitDecision(false, Math.max(0L, remainingTokens), Math.max(1L, retryAfterMillis), resetEpochMillis);
    }
}