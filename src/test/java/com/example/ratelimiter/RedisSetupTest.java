package com.example.ratelimiter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.script.RedisScript;

/** Proves the test setup works, and shows how a Lua script is called from Java. */
class RedisSetupTest extends RedisTestSupport {

	@Test
	void scriptsReceiveKeysAndArgumentsAndReturnLists() {
		RedisScript<List> script = RedisScript.of("return { KEYS[1], tonumber(ARGV[1]) + 1 }", List.class);
		assertThat(redis.execute(script, List.of("some-key"), "41")).isEqualTo(List.of("some-key", 42L));
	}
}
