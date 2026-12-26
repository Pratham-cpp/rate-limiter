# Rate limiter

A small Java library that limits how often something may happen, shared between servers through Redis.
Meant for [url-shortener-api](https://github.com/Pratham-cpp/url-shortener-api) and
[ticket-booking-api](https://github.com/Pratham-cpp/ticket-booking-api); neither is connected yet, see [PLAN.md](PLAN.md).

**Status: skeleton.** The project, the Redis test setup and CI work. The algorithm is not written yet and
throws `UnsupportedOperationException`; its tests are disabled. See [GUIDE.md](GUIDE.md).

```java
RedisRateLimiter limiter = new RedisRateLimiter(stringRedisTemplate);
Decision decision = limiter.tryAcquire("login:" + who, 10, Duration.ofMinutes(1));
if (!decision.allowed()) { /* answer 429, Retry-After: decision.retryAfter() */ }
```

Tests need Docker: `./mvnw verify`

## Design notes

- **A library, not a service.** A separate service would add a network call to every request and one more
  thing that can fail. Servers already share Redis, and that is all the coordination needed.
