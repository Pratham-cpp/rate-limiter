package com.example.ratelimiter;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/** TODO: fill these in, ideally before the code. Remove {@code @Disabled} as you go. */
class RedisRateLimiterTest extends RedisTestSupport {

	@Test
	void unfinishedLimiterFailsLoudly() { // delete once the limiter exists
		assertThatThrownBy(() -> new RedisRateLimiter(redis).tryAcquire("key", 5, Duration.ofSeconds(1)))
			.isInstanceOf(UnsupportedOperationException.class);
	}

	@Test
	@Disabled("TODO: exactly `limit` requests pass, the next one is refused")
	void allowsUpToTheLimit() {
	}

	@Test
	@Disabled("TODO: waiting for retryAfter is enough, and waiting clearly less is not")
	void retryAfterIsHonest() {
	}

	@Test
	@Disabled("TODO: using up one key does not affect another")
	void keysAreIndependent() {
	}

	@Test
	@Disabled("TODO: no key is left in Redis after the window has passed")
	void idleKeysExpire() {
	}

	/**
	 * TODO: the most important test. Start many threads that all call tryAcquire on the same key at the
	 * same moment (a CountDownLatch lines them up), use two RedisRateLimiter instances to stand for two
	 * servers, and count how many were allowed. It must be exactly the limit, every time.
	 * To see the test do its job, replace the script with separate GET and SET calls: it should fail.
	 */
	@Test
	@Disabled("TODO: the limit holds under concurrent load")
	void limitHoldsUnderConcurrentLoad() {
	}
}
