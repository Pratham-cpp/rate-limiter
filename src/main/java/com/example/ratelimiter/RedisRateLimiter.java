package com.example.ratelimiter;

import java.time.Duration;
import java.util.List;

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

/**
 * Limits how often something may happen, counted in Redis so that all servers share one count.
 * The algorithm is a token bucket and lives in rate_limiter.lua; GUIDE.md explains it.
 * One instance can be shared by all threads.
 */
public class RedisRateLimiter {

	/** Lua numbers are doubles, which hold whole numbers exactly only up to this size. */
	private static final long MAX_EXACT = 1L << 53;

	@SuppressWarnings("rawtypes") // the script returns a list of two numbers: allowed (1 or 0), wait in ms
	private static final RedisScript<List> SCRIPT = RedisScript.of(new ClassPathResource("rate_limiter.lua",
			RedisRateLimiter.class.getClassLoader()), List.class);

	private final StringRedisTemplate redis;
	private final String prefix;

	/** @param app name of the application, so that two applications can use one Redis without sharing counts */
	public RedisRateLimiter(StringRedisTemplate redis, String app) {
		if (app == null || app.isBlank()) {
			throw new IllegalArgumentException("app must not be empty");
		}
		this.redis = redis;
		this.prefix = "rate:" + app + ":";
	}

	/**
	 * Counts one request.
	 *
	 * @param key    who or what is limited, for example "login:3f2a..."
	 * @param limit  how many requests are allowed at once, and on average per window
	 * @param window how long an empty bucket takes to fill up again
	 * @throws org.springframework.dao.DataAccessException if Redis cannot be reached; the caller decides
	 *         whether to let the request through
	 */
	public Decision tryAcquire(String key, int limit, Duration window) {
		long millis = window.toMillis();
		if (limit < 1 || millis < 1 || millis > MAX_EXACT / limit) {
			throw new IllegalArgumentException("Not a usable limit: " + limit + " per " + window);
		}
		List<?> answer = redis.execute(SCRIPT, List.of(prefix + key), String.valueOf(limit), String.valueOf(millis));
		boolean allowed = (Long) answer.get(0) == 1;
		return allowed ? Decision.allow() : Decision.refuse(Duration.ofMillis((Long) answer.get(1)));
	}
}
