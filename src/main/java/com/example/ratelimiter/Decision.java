package com.example.ratelimiter;

import java.time.Duration;

/**
 * The answer for one request.
 *
 * @param allowed    whether the request may go ahead
 * @param retryAfter how long to wait before trying again; zero when allowed
 */
public record Decision(boolean allowed, Duration retryAfter) {

	public static Decision allow() {
		return new Decision(true, Duration.ZERO);
	}

	public static Decision refuse(Duration retryAfter) {
		return new Decision(false, retryAfter);
	}
}
