# Rate limiter

A small Java library that limits how often something may happen, shared between servers through Redis.
Meant for [url-shortener-api](https://github.com/Pratham-cpp/url-shortener-api) and
[ticket-booking-api](https://github.com/Pratham-cpp/ticket-booking-api); neither is connected yet, see [PLAN.md](PLAN.md).

**Status:** written and tested, not published yet. [GUIDE.md](GUIDE.md) explains how it works.

```java
RedisRateLimiter limiter = new RedisRateLimiter(stringRedisTemplate, "shortener");
Decision decision = limiter.tryAcquire("login:" + who, 10, Duration.ofMinutes(1));
if (!decision.allowed()) { /* answer 429, Retry-After: decision.retryAfter() */ }
```

Tests need Docker: `./mvnw verify`

## Design notes

- **A library, not a service.** A separate service would add a network call to every request and one more
  thing that can fail. Servers already share Redis, and that is all the coordination needed.
- **Token bucket.** Two numbers per key and short bursts are fine. The cost: nearly twice the limit can pass in the first window.
- **A Lua script** reads, decides and writes in one step, so two servers cannot both take the last token.
- **Whole numbers only.** The script counts credit instead of fractions of tokens, so rounding cannot make `retryAfter` wrong.
- **A required app name** in every key, so two applications can use one Redis without sharing counts.
