package com.ratelimiter.core;

import java.util.Objects;

public record RateLimitKey(String namespace, String subject, String scope) {
    public RateLimitKey {
        Objects.requireNonNull(namespace, "namespace must not be null");
        Objects.requireNonNull(subject, "subject must not be null");
        Objects.requireNonNull(scope, "scope must not be null");
    }
}