package com.ratelimiter.core;

@FunctionalInterface
public interface PolicyResolver {
    RateLimitPolicy resolve(RateLimitKey key);
}