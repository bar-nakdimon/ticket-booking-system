package com.barnakdimon.ticketbooking.security;

import java.util.List;

import com.barnakdimon.ticketbooking.common.TooManyRequestsException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/**
 * Stops password guessing. If Redis is unavailable, logins continue without a limit, because the
 * alternative is that nobody can log in.
 */
@Component
class LoginLimiter {

	private static final Logger log = LoggerFactory.getLogger(LoginLimiter.class);

	/** Counting and setting the time to live together means that a counter can never stay forever. */
	private static final RedisScript<Long> COUNT = RedisScript.of("""
			local attempts = redis.call('INCR', KEYS[1])
			if attempts == 1 then
				redis.call('PEXPIRE', KEYS[1], ARGV[1])
			end
			return attempts
			""", Long.class);

	private final StringRedisTemplate redis;

	private final SecurityProperties properties;

	LoginLimiter(StringRedisTemplate redis, SecurityProperties properties) {
		this.redis = redis;
		this.properties = properties;
	}

	/**
	 * Counts an attempt before the password is checked. Counting only failures afterwards would let
	 * many parallel attempts pass before the first failure was counted.
	 */
	void countAttempt(String normalizedEmail) {
		Long attempts;
		try {
			attempts = redis.execute(COUNT, List.of(key(normalizedEmail)),
					Long.toString(properties.loginLockDuration().toMillis()));
		}
		catch (DataAccessException ex) {
			log.warn("Redis is unavailable, login attempts are not limited: {}", ex.getMessage());
			return;
		}
		if (attempts != null && attempts > properties.maxLoginAttempts()) {
			throw new TooManyRequestsException("Too many login attempts, try again later");
		}
	}

	void reset(String normalizedEmail) {
		try {
			redis.delete(key(normalizedEmail));
		}
		catch (DataAccessException ex) {
			log.warn("Could not reset login attempts in Redis: {}", ex.getMessage());
		}
	}

	private static String key(String normalizedEmail) {
		return "login:attempts:" + normalizedEmail;
	}

}
