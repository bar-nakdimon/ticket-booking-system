package com.barnakdimon.ticketbooking;

import java.util.List;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Helpers for tests that call the API. These tests are not @Transactional: a test transaction would
 * wrap the application's own transactions and hide whether they really commit and roll back.
 */
@IntegrationTest
public abstract class ApiTestSupport {

	@Autowired
	protected MockMvcTester mvc;

	@Autowired
	protected JdbcClient jdbc;

	@Autowired
	protected StringRedisTemplate redis;

	@AfterEach
	void deleteData() {
		jdbc.sql("TRUNCATE users, venues, seats, events, tickets, bookings, booking_tickets, payments").update();
		clearRedis();
	}

	protected void clearRedis() {
		redis.execute((RedisCallback<Void>) (RedisConnection connection) -> {
			connection.serverCommands().flushAll();
			return null;
		});
	}

	protected long createUser(String email) {
		return jdbc.sql("INSERT INTO users (email, password_hash) VALUES (?, '!') RETURNING id")
			.param(email)
			.query(Long.class)
			.single();
	}

	protected long createVenue(int seats) {
		return id(post("/api/venues", """
				{"name": "Main Hall", "city": "Tel Aviv",
				 "sections": [{"name": "A", "rows": 1, "seatsPerRow": %d}]}""".formatted(seats)));
	}

	protected long createEvent(long venueId) {
		return id(post("/api/events", """
				{"venueId": %d, "name": "Concert", "startsAt": "2099-01-01T18:00:00Z", "ticketPrice": 99.90}"""
			.formatted(venueId)));
	}

	protected List<Long> ticketIds(long eventId) {
		return jdbc.sql("SELECT id FROM tickets WHERE event_id = ? ORDER BY id")
			.param(eventId)
			.query(Long.class)
			.list();
	}

	protected MvcTestResult post(String path, String json) {
		return mvc.post().uri(path).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
	}

	protected static long id(MvcTestResult result) {
		try {
			return JsonPath.<Number>read(result.getResponse().getContentAsString(), "$.id").longValue();
		}
		catch (Exception ex) {
			throw new IllegalStateException("No id in response: " + result, ex);
		}
	}

}
