# Writing the rate limiter

This is your part. The project, the Redis test setup and the surrounding application code exist; the
algorithm, the Lua script and its tests are left as TODOs.

## The problem

The URL shortener must limit logins per IP address (against password guessing), redirects per IP
address (against scraping) and link creation per user (against spam). The limits have to hold

- **across servers:** a counter in one server's memory misses requests handled by another, so the
  count lives in Redis;
- **under concurrency:** the obvious version has a race.

```
server A: GET count  -> 9          server B: GET count  -> 9
server A: 9 < 10, allow            server B: 9 < 10, allow
server A: SET count 10             server B: SET count 10      two allowed, one counted
```

Reading, deciding and writing must happen as one step. Redis runs a Lua script without letting
anything else run in between, which is exactly that.

## Choose an algorithm

| | How it works | Memory per key | Behaviour |
|---|---|---|---|
| Fixed window | One counter per minute | 1 number | Up to twice the limit around the change of minute |
| Sliding window log | Timestamp of every request in a sorted set | 1 entry per request | Exact, but costly for high limits |
| Token bucket | Bucket refills at a steady rate, each request takes one token | 2 numbers | Allows a short burst, then a steady rate |

Your specification allows token bucket or sliding window. Pick one, and be ready to say why and what
it costs. For a token bucket, work out on paper first: the refill rate from `limit` and `window`, the
tokens after some time has passed, and the wait until one whole token is there.

## Order of work

1. `allowsUpToTheLimit`, then the simplest script that passes.
2. `keysAreIndependent`, `retryAfterIsHonest`, `idleKeysExpire`.
3. `limitHoldsUnderConcurrentLoad`.

`RedisSetupTest` shows how to call a script. To try one by hand:
`docker run --rm -it redis:8-alpine sh`, then `redis-server --daemonize yes` and `redis-cli EVAL "..." 1 key 5 1000`.

## Questions to be ready for

- Why Lua and not `MULTI`/`EXEC`? Why not `INCR` with `EXPIRE`?
- What happens when Redis is down? (See `RateLimitInterceptor` in the application.)
- What happens to all other clients while a slow script runs?
- What changes with Redis Cluster?

## When you are done

Ask Claude to review it. Then connect it to `url-shortener-api`:

1. Make the library available to the build. With a public repository, [JitPack](https://jitpack.io) can
   serve a Git tag as a Maven dependency without any account; check that it supports this build first.
   For a local try, `./mvnw install` here is enough.
2. Add the dependency, and replace the bean marked `TODO(part 5)` in `RateLimitConfig`:

```java
@Bean
RateLimiter rateLimiter(StringRedisTemplate redis) {
	RedisRateLimiter limiter = new RedisRateLimiter(redis);
	return (key, limit, window) -> {
		com.example.ratelimiter.Decision d = limiter.tryAcquire("rate:" + key, limit, window);
		return new RateLimiter.Decision(d.allowed(), d.retryAfter());
	};
}
```
