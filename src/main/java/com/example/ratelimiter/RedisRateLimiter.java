package com.example.ratelimiter;

import java.time.Duration;

import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Limits how often something may happen, counted in Redis so that all servers share one count.
 * Read GUIDE.md first.
 */
public class RedisRateLimiter {

	private final StringRedisTemplate redis;

	public RedisRateLimiter(StringRedisTemplate redis) {
		this.redis = redis;
		// TODO 1: Load src/main/resources/rate_limiter.lua as a RedisScript, once, here.
	}

	/**
	 * Counts one request.
	 *
	 * @param key    who or what is limited, for example "login:3f2a..."
	 * @param limit  how many requests are allowed per window
	 * @param window length of the window
	 */
	public Decision tryAcquire(String key, int limit, Duration window) {
		// TODO 2: Check the arguments. What should limit = 0 or an empty window mean?
		// TODO 3: Run the script with the key and the numbers it needs.
		// TODO 4: Turn its answer into a Decision, including how long to wait when refused.
		throw new UnsupportedOperationException("The rate limiter is not written yet, see GUIDE.md");
	}
}
