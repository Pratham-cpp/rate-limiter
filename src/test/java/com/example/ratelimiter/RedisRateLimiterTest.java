package com.example.ratelimiter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

class RedisRateLimiterTest extends RedisTestSupport {

	/** So long that nothing noticeable refills during a test. */
	private static final Duration LONG = Duration.ofHours(1);

	private final RedisRateLimiter limiter = new RedisRateLimiter(redis, "test");
	private final String key = UUID.randomUUID().toString(); // JUnit makes a new instance, so a new key, per test

	private static int allowed(RedisRateLimiter limiter, String key, int attempts, int limit, Duration window) {
		int allowed = 0;
		for (int i = 0; i < attempts; i++) {
			if (limiter.tryAcquire(key, limit, window).allowed()) {
				allowed++;
			}
		}
		return allowed;
	}

	@Test
	void allowsUpToTheLimit() {
		for (int i = 0; i < 5; i++) {
			assertThat(limiter.tryAcquire(key, 5, LONG)).isEqualTo(Decision.allow());
		}
		Decision sixth = limiter.tryAcquire(key, 5, LONG);
		assertThat(sixth.allowed()).isFalse();
		// One request comes back every 12 minutes. A little of that has already passed.
		assertThat(sixth.retryAfter()).isBetween(Duration.ofMinutes(11), Duration.ofMinutes(12));
	}

	@Test
	void retryAfterIsHonest() throws Exception {
		Duration window = Duration.ofSeconds(4); // one request comes back every 2 seconds
		allowed(limiter, key, 2, 2, window);
		Duration wait = limiter.tryAcquire(key, 2, window).retryAfter();

		Thread.sleep(wait.dividedBy(2));
		assertThat(limiter.tryAcquire(key, 2, window).allowed()).as("half the wait").isFalse();
		Thread.sleep(wait.dividedBy(2).plusMillis(5));
		assertThat(limiter.tryAcquire(key, 2, window).allowed()).as("the whole wait").isTrue();
		assertThat(limiter.tryAcquire(key, 2, window).allowed()).as("only one came back").isFalse();
	}

	@Test
	void refusedRequestsDoNotMakeTheWaitLonger() {
		allowed(limiter, key, 1, 1, LONG);
		Duration first = limiter.tryAcquire(key, 1, LONG).retryAfter();
		allowed(limiter, key, 50, 1, LONG);
		assertThat(limiter.tryAcquire(key, 1, LONG).retryAfter()).isLessThanOrEqualTo(first);
	}

	@Test
	void savedRequestsNeverExceedTheLimit() {
		// Last used 10 windows ago, and the key is still there: a full bucket, not ten.
		long longAgo = System.currentTimeMillis() - LONG.toMillis() * 10;
		redis.opsForHash().put("rate:test:" + key, "credit", "0");
		redis.opsForHash().put("rate:test:" + key, "at", String.valueOf(longAgo));
		assertThat(allowed(limiter, key, 10, 3, LONG)).isEqualTo(3);
	}

	@Test
	void keysAreIndependent() {
		allowed(limiter, key, 3, 3, LONG);
		assertThat(limiter.tryAcquire(key, 3, LONG).allowed()).isFalse();
		assertThat(limiter.tryAcquire(key + "-other", 3, LONG).allowed()).isTrue();
	}

	@Test
	void applicationsAreIndependent() {
		allowed(limiter, key, 3, 3, LONG);
		assertThat(limiter.tryAcquire(key, 3, LONG).allowed()).isFalse();
		assertThat(new RedisRateLimiter(redis, "other-app").tryAcquire(key, 3, LONG).allowed()).isTrue();
	}

	@Test
	void idleKeysExpire() throws Exception {
		limiter.tryAcquire(key, 5, Duration.ofMillis(500));
		assertThat(redis.hasKey("rate:test:" + key)).isTrue();
		Thread.sleep(600);
		assertThat(redis.hasKey("rate:test:" + key)).isFalse();
	}

	/** Two limiters stand for two servers. A limiter that reads and writes in separate steps fails here. */
	@Test
	void limitHoldsUnderConcurrentLoad() throws Exception {
		int threads = 32;
		List<RedisRateLimiter> servers = List.of(limiter, new RedisRateLimiter(redis, "test"));
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Integer>> results = new ArrayList<>();
		try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
			for (int i = 0; i < threads; i++) {
				RedisRateLimiter server = servers.get(i % 2);
				results.add(pool.submit(() -> {
					start.await(); // everyone begins at the same moment
					return allowed(server, key, 20, 100, LONG);
				}));
			}
			start.countDown();
		}
		int total = 0;
		for (Future<Integer> result : results) {
			total += result.get();
		}
		assertThat(total).as("640 attempts, limit 100").isEqualTo(100);
	}

	@Test
	void unusableLimitsAreRejected() {
		assertThatIllegalArgumentException().isThrownBy(() -> limiter.tryAcquire(key, 0, LONG));
		assertThatIllegalArgumentException().isThrownBy(() -> limiter.tryAcquire(key, 5, Duration.ZERO));
		assertThatIllegalArgumentException().isThrownBy(() -> limiter.tryAcquire(key, 5, Duration.ofSeconds(-1)));
		assertThatIllegalArgumentException().isThrownBy(() -> limiter.tryAcquire(key, Integer.MAX_VALUE, Duration.ofDays(365)));
		assertThatIllegalArgumentException().isThrownBy(() -> new RedisRateLimiter(redis, " "));
	}
}
