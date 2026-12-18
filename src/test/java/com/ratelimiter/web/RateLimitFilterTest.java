package com.ratelimiter.web;

import com.ratelimiter.bucket.TokenBucketRateLimiter;
import com.ratelimiter.core.RateLimitPolicy;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RateLimitFilterTest {

    @Test
    void returns429AfterCapacityExhausted() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-12-18T14:00:00Z"), ZoneOffset.UTC);
        RateLimitPolicy policy = new RateLimitPolicy(1, 1, Duration.ofSeconds(60), Duration.ofMinutes(5));
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(k -> policy, clock);
        RateLimitFilter filter = new RateLimitFilter(limiter);

        MockHttpServletRequest req1 = new MockHttpServletRequest("GET", "/api/ping");
        req1.addHeader("X-Client-Id", "c1");
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        filter.doFilter(req1, res1, new MockFilterChain());
        assertEquals(200, res1.getStatus());

        MockHttpServletRequest req2 = new MockHttpServletRequest("GET", "/api/ping");
        req2.addHeader("X-Client-Id", "c1");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        filter.doFilter(req2, res2, new MockFilterChain());
        assertEquals(429, res2.getStatus());
    }
}