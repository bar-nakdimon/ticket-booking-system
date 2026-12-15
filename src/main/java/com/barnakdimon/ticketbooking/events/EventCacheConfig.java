package com.barnakdimon.ticketbooking.events;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
class EventCacheConfig {

	static final String EVENTS = "events";

	static final String TICKETS = "tickets";

	/** Events rarely change, and creating one clears the list. */
	private static final Duration EVENTS_TTL = Duration.ofMinutes(10);

	/** Ticket status changes all the time, so it is only kept briefly and never cleared by hand. */
	private static final Duration TICKETS_TTL = Duration.ofSeconds(2);

	/**
	 * By default, cache writes and removals finish in the background, so an old list could still be
	 * read, or even stored, after a new event was created. Immediate writes wait for Redis.
	 */
	@Bean
	RedisCacheManagerBuilderCustomizer eventCaches(RedisConnectionFactory redis, ObjectMapper json) {
		return builder -> builder
			.cacheWriter(RedisCacheWriter.create(redis, writer -> writer.immediateWrites()))
			.withCacheConfiguration(EVENTS, listOf(EventResponse.class, EVENTS_TTL, json))
			.withCacheConfiguration(TICKETS, listOf(TicketResponse.class, TICKETS_TTL, json));
	}

	private static RedisCacheConfiguration listOf(Class<?> type, Duration ttl, ObjectMapper json) {
		JavaType listType = json.getTypeFactory().constructCollectionType(List.class, type);
		return RedisCacheConfiguration.defaultCacheConfig()
			.entryTtl(ttl)
			.serializeValuesWith(SerializationPair.fromSerializer(new JacksonJsonRedisSerializer<>(json, listType)));
	}

}
