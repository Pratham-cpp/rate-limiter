# How the rate limiter works

## The problem

An app must limit logins against password guessing, and other requests against scraping and spam. The limit has to hold

- **across servers:** a counter in one server's memory misses requests handled by another, so the count is in Redis;
- **under concurrency:** the obvious version has a race.

```
server A: GET count  -> 9          server B: GET count  -> 9
server A: 9 < 10, allow            server B: 9 < 10, allow
server A: SET count 10             server B: SET count 10      two allowed, one counted
```

Reading, deciding and writing must happen as one step. Redis runs a Lua script without letting any other
command run in between, which is exactly that.

## The algorithm: token bucket

Each key has a bucket that holds up to `limit` tokens. A request takes one, and an empty bucket refuses. Tokens come
back at a steady rate. No timer is needed: the next request works out how many came back since the last one.

| | Memory per key | Behaviour |
|---|---|---|
| Fixed window | 1 number | Up to twice the limit around the change of minute |
| Sliding window log | 1 entry per request | Exact, but costly for high limits |
| **Token bucket** | 2 numbers | A burst up to the limit, then a steady rate |

The cost: a full bucket plus what refills meanwhile means nearly twice the limit can pass in the first window.

## Credit instead of tokens

With 10 requests per minute, one millisecond adds 10 / 60000 = 0.000166... tokens. Computers round such fractions, so
a caller who waits exactly as long as told could still be refused. Multiplying everything by the window
(60000 ms) removes the fractions:

| | Tokens | Credit (tokens × window) |
|---|---|---|
| Full bucket | 10 | 600000 |
| One request costs | 1 | 60000 |
| One millisecond adds | 0.000166... | 10 |

Example, starting when the last token was used:

| Time | Credit | Answer |
|---|---|---|
| 0 s | 0 | refused, wait 60000 / 10 = 6000 ms |
| 3 s | 30000 | refused, wait 30000 / 10 = 3000 ms |
| 6 s | 60000 | allowed, 0 left |

## One request, step by step

1. `RedisRateLimiter.tryAcquire` checks the numbers and sends the key, limit and window to the script.
2. The script asks Redis for the time and reads the bucket: `credit`, and `at`, the time it was saved.
   No bucket means a full one.
3. It adds `milliseconds passed × limit`, but never more than a full bucket.
4. Less credit than one request costs: it returns `{0, wait}` and saves nothing.
5. Otherwise it takes the cost off, saves, sets the key to expire after one window, and returns `{1, 0}`.
6. Java turns the two numbers into a `Decision`.

## Questions to be ready for

- **Why Lua and not `MULTI`/`EXEC`?** `MULTI` only queues commands: you cannot read a value and decide on it halfway.
  `WATCH` with retries can, but retries pile up exactly when many requests hit one key.
- **Why not `INCR` with `EXPIRE`?** That is a fixed window, with double the limit around the change of minute. And if
  the app dies between the two commands, the key never expires and the visitor stays blocked.
- **Why Redis' clock?** Clocks of several app servers differ. With one clock, that cannot matter.
- **Why is nothing saved for a refused request?** Otherwise a client that retries too often would never get in again,
  and `retryAfter` would be wrong.
- **Why does the key expire after one window?** By then the bucket is full again, which is the same as no bucket. So
  memory is used only for recent visitors.
- **What if Redis is down?** The library throws, and the app decides. Our apps let the request through and log it.
- **What does a slow script do to others?** Redis runs commands one at a time, so everybody waits. This script has no loops
  and touches one key.
- **What about Redis Cluster?** The script uses only one key, so all its data is on one node. It works unchanged.
- **How do you know it is correct?** 32 threads through two limiters make 640 attempts, and exactly 100 pass. The same
  test fails if the script is replaced by separate read and write commands.

## Connect it to an app

```java
RedisRateLimiter limiter = new RedisRateLimiter(stringRedisTemplate, "shortener");
```

The second argument keeps two apps in one Redis apart. The remaining steps are in [PLAN.md](PLAN.md).
