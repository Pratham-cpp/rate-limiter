package com.example.ratelimiter;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;

/** Starts a real Redis for the tests that extend this class. */
abstract class RedisTestSupport {

	private static final GenericContainer<?> REDIS = new GenericContainer<>("redis:8-alpine").withExposedPorts(6379);
	private static LettuceConnectionFactory connections;

	static StringRedisTemplate redis;

	@BeforeAll
	static void connect() {
		REDIS.start(); // does nothing if it already runs; removed when the JVM ends
		connections = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getFirstMappedPort());
		connections.afterPropertiesSet();
		connections.start();
		redis = new StringRedisTemplate(connections);
	}

	@AfterAll
	static void disconnect() {
		connections.destroy();
	}
}
