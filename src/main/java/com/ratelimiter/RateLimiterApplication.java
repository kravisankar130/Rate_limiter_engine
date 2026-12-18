package com.ratelimiter;

import com.ratelimiter.bucket.TokenBucketRateLimiter;
import com.ratelimiter.cleanup.BucketEvictionTask;
import com.ratelimiter.core.PolicyResolver;
import com.ratelimiter.core.RateLimitPolicy;
import com.ratelimiter.core.RateLimiter;
import com.ratelimiter.resilience.ResilientRateLimiter;
import com.ratelimiter.web.RateLimitFilter;
import com.ratelimiter.web.RateLimitProperties;
import com.ratelimiter.window.SlidingWindowRateLimiter;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Duration;

@SpringBootApplication
@EnableConfigurationProperties(RateLimitProperties.class)
public class RateLimiterApplication {

    public static void main(String[] args) {
        SpringApplication.run(RateLimiterApplication.class, args);
    }

    @Bean
    Clock rateLimitClock() {
        return Clock.systemUTC();
    }

    @Bean
    PolicyResolver policyResolver(RateLimitProperties props) {
        RateLimitPolicy policy = new RateLimitPolicy(
                props.defaultCapacity(),
                props.defaultRefillTokens(),
                Duration.ofSeconds(props.defaultWindowSeconds()),
                Duration.ofSeconds(props.idleTtlSeconds())
        );
        return key -> policy;
    }

    @Bean(destroyMethod = "close")
    BucketEvictionTask bucketEvictionTask(RateLimiter rateLimiter, RateLimitProperties props) {
        BucketEvictionTask task = new BucketEvictionTask(rateLimiter);
        task.start(props.evictionIntervalSeconds());
        return task;
    }

    @Bean
    RateLimiter rateLimiter(PolicyResolver resolver, Clock clock, RateLimitProperties props) {
        RateLimiter delegate = "sliding-window".equalsIgnoreCase(props.strategy())
                ? new SlidingWindowRateLimiter(resolver, clock)
                : new TokenBucketRateLimiter(resolver, clock);
        return new ResilientRateLimiter(delegate, props.failureMode(), clock);
    }

    @Bean
    FilterRegistrationBean<RateLimitFilter> rateLimitFilterRegistration(RateLimiter rateLimiter) {
        FilterRegistrationBean<RateLimitFilter> bean = new FilterRegistrationBean<>();
        bean.setFilter(new RateLimitFilter(rateLimiter));
        bean.addUrlPatterns("/api/*");
        bean.setOrder(1);
        return bean;
    }

    @RestController
    static class DemoController {
        @GetMapping("/api/ping")
        String ping() {
            return "pong";
        }
    }
}