package com.barnakdimon.ticketbooking.booking;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/**
 * Turns away requests for tickets that are already held before they reach PostgreSQL. It only saves
 * work and never decides who gets a ticket, so every Redis failure means "continue to PostgreSQL".
 */
@Component
class HoldGate {

	private static final Logger log = LoggerFactory.getLogger(HoldGate.class);

	/** Redis runs a script without interruption, so either all the tickets are marked or none. */
	private static final RedisScript<Boolean> ENTER = RedisScript.of("""
			for _, key in ipairs(KEYS) do
				if redis.call('EXISTS', key) == 1 then
					return 0
				end
			end
			for _, key in ipairs(KEYS) do
				redis.call('SET', key, ARGV[1], 'PX', ARGV[2])
			end
			return 1
			""", Boolean.class);

	/** Deletes only entries with our token: by now a key may belong to someone else's newer hold. */
	private static final RedisScript<Void> LEAVE = RedisScript.of("""
			for _, key in ipairs(KEYS) do
				if redis.call('GET', key) == ARGV[1] then
					redis.call('DEL', key)
				end
			end
			""");

	private final StringRedisTemplate redis;

	private final BookingProperties properties;

	HoldGate(StringRedisTemplate redis, BookingProperties properties) {
		this.redis = redis;
		this.properties = properties;
	}

	/** Returns false only if Redis knows that at least one of the tickets is taken. */
	boolean tryEnter(Collection<Long> ticketIds, UUID token) {
		try {
			return !Boolean.FALSE.equals(redis.execute(ENTER, keys(ticketIds), token.toString(),
					Long.toString(properties.holdDuration().toMillis())));
		}
		catch (DataAccessException ex) {
			log.warn("Redis is unavailable, continuing with PostgreSQL only: {}", ex.getMessage());
			return true;
		}
	}

	/** If this fails, the entries disappear by themselves when their time to live ends. */
	void leave(Collection<Long> ticketIds, UUID token) {
		try {
			redis.execute(LEAVE, keys(ticketIds), token.toString());
		}
		catch (DataAccessException ex) {
			log.warn("Could not release tickets {} in Redis: {}", ticketIds, ex.getMessage());
		}
	}

	static String key(long ticketId) {
		return "hold:ticket:" + ticketId;
	}

	private static List<String> keys(Collection<Long> ticketIds) {
		return ticketIds.stream().map(HoldGate::key).toList();
	}

}
