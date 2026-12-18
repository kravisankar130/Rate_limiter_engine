# Rate Limiter Engine (Java 21 + Spring Boot)

- Core contracts in `com.ratelimiter.core`
- CAS `TokenBucketRateLimiter` with `RateLimitKey`-safe eviction
- Weighted `SlidingWindowRateLimiter`
- `ResilientRateLimiter` (`FAIL_OPEN` / `FAIL_CLOSED`)
- Scheduled `BucketEvictionTask`
- Spring Boot `OncePerRequestFilter` emitting `X-RateLimit-*` and `Retry-After`

Run tests: `mvn test`
Run app: `mvn spring-boot:run`