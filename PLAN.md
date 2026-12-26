# Plan: one rate limiter for two apps

Goal: one small library, used by [url-shortener-api](https://github.com/Pratham-cpp/url-shortener-api) and
[ticket-booking-api](https://github.com/Pratham-cpp/ticket-booking-api). Both run Java 25 and Spring Boot 4.2.1;
the library is built for Java 21, so it works in both.

## Decisions

| Question | Choice | Why |
|---|---|---|
| Library or gateway? | Library | No third server to host, and it knows the logged-in user. A gateway pays off with many services in different languages |
| Algorithm | Token bucket | Two numbers per key, allows short bursts. Cost: up to nearly twice the limit in the first window |
| Where is the count? | Redis, changed by one Lua script | Correct across servers and under concurrency |
| How do the apps get it? | [JitPack](https://jitpack.io), by Git tag | Free, no tokens. Needs this repository to be public |
| Redis is down? | The app lets requests through and logs it | Working without limits beats refusing everyone |

## What belongs where

| In the library | In each app |
|---|---|
| Token bucket, Lua script, key prefix, `Decision` | Which requests are limited, and the limits |
| Tests of the algorithm | Finding and hashing the visitor's IP address |
| | The 429 answer, in that app's own error format |

The library must never mention links, logins or bookings.

**Key prefix.** If both apps use one Redis database, `login:<ip>` would be one shared count. So the prefix becomes
a required constructor argument: `new RedisRateLimiter(redis, "shortener")` and `new RedisRateLimiter(redis, "tickets")`.

## Phase 1: the library

- [x] Add the prefix to the constructor
- [x] `rate_limiter.lua` and `RedisRateLimiter` (see [GUIDE.md](GUIDE.md))
- [x] The five tests, including the concurrent one, plus: two prefixes do not affect each other

Done when: `./mvnw verify` passes with no disabled test.

## Phase 2: publish

- [x] `jitpack.yml`: Java 21, and build without tests, because they need Docker (CI has already run them)
- [ ] Check the whole Git history for secrets, then make the repository public
- [ ] Tag `v0.1.0` and check that JitPack builds it

Apps use a fixed tag, never `main-SNAPSHOT`, so a change here cannot break them by surprise. Released tags are never moved.

Done when: an empty project can download `com.github.Pratham-cpp:rate-limiter:v0.1.0`.

## Phase 3: URL shortener

Most of it exists: the interceptor, hashed IP addresses, limits, 429 answer and their tests.

- [ ] Add the dependency, and replace the bean marked `TODO(part 5)` in `RateLimitConfig`
- [ ] Test with a real Redis: the 11th login within a minute gets 429
- [ ] Deploy, and check that `TRUSTED_PROXIES` is right for Render

| Request | Limit | Per |
|---|---|---|
| Login | 10 a minute | IP address |
| Redirect | 120 a minute | IP address |
| Create a link | 20 a minute | user |
| Ask a question (new) | decide from the free Gemini limits | user |

## Phase 4: ticket booking

Nothing exists yet, and the app has no Redis.

- [ ] Redis in `compose.yaml`, in the tests (Testcontainers) and on Upstash, with `REDIS_URL` in Render
- [ ] Short Redis timeouts, but a long enough connection timeout for Render's slow free servers
- [ ] Redis must not count in the health check, or an outage there would mark a working app as down
- [ ] Interceptor with the limits below, hashed IP addresses, and a 429 with `Retry-After` from `ApiErrorHandler`
- [ ] Add `Retry-After` to the CORS exposed headers, and show a "try again in N seconds" message in the UI
- [ ] Check which IP address the app sees on Render. If it is a proxy's, all visitors share one limit
- [ ] The load tests come from one IP address, so they need higher limits
- [ ] Replace the "Known gap" note in its README, which still plans a gateway
- [ ] Staging first, then production

| Request | Limit to start with | Per | Against |
|---|---|---|---|
| Login | 10 a minute | IP address | Password guessing |
| Sign up | 10 an hour | IP address | Fake accounts |
| Create a booking | 10 a minute | user | Holding seats over and over |

An IP address can be a whole college or office, so the limits must not be too tight. And a rate limit only slows
down seat hoarding: stopping it needs a cap on how many seats one user may hold at once, which is a booking rule.

## Risks

- **Free Redis:** Upstash's free plan includes 500,000 commands a month. Every limited request uses at least one,
  so watch the usage. Not yet checked: whether commands inside a script are counted separately.
- **JitPack is a third party.** If it is down, new builds of both apps fail, but running apps are not affected.
  Alternative: GitHub Packages, which needs a token in every build.
