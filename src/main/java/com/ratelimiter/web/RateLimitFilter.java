package com.ratelimiter.web;

import com.ratelimiter.core.RateLimitDecision;
import com.ratelimiter.core.RateLimitKey;
import com.ratelimiter.core.RateLimiter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Objects;

public final class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimiter rateLimiter;

    public RateLimitFilter(RateLimiter rateLimiter) {
        this.rateLimiter = Objects.requireNonNull(rateLimiter);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String subject = request.getHeader("X-Client-Id");
        if (subject == null || subject.isBlank()) {
            subject = request.getRemoteAddr();
        }
        String scope = request.getMethod() + ":" + request.getRequestURI();
        RateLimitKey key = new RateLimitKey("http", subject, scope);

        RateLimitDecision decision = rateLimiter.tryAcquire(key);
        response.setHeader("X-RateLimit-Remaining", Long.toString(decision.remainingTokens()));
        response.setHeader("X-RateLimit-Reset-Epoch-Ms", Long.toString(decision.resetEpochMillis()));

        if (!decision.allowed()) {
            long retrySeconds = Math.max(1L, (decision.retryAfterMillis() + 999L) / 1000L);
            response.setStatus(429);
            response.setHeader("Retry-After", Long.toString(retrySeconds));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"error\":\"Too Many Requests\",\"retryAfterMs\":" + decision.retryAfterMillis() + "}");
            return;
        }

        filterChain.doFilter(request, response);
    }
}