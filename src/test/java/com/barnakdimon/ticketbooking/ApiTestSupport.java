package com.barnakdimon.ticketbooking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Instant;
import java.util.List;

import com.barnakdimon.ticketbooking.security.TokenService;
import com.barnakdimon.ticketbooking.users.Role;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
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

	protected static final Instant EVENT_START = Instant.parse("2099-01-01T18:00:00Z");

	@Autowired
	protected MockMvcTester mvc;

	@Autowired
	protected JdbcClient jdbc;

	@Autowired
	protected StringRedisTemplate redis;

	@Autowired
	protected MovableClock clock;

	@Autowired
	private TokenService tokens;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@AfterEach
	void deleteData() {
		clock.reset();
		jdbc.sql("TRUNCATE users, venues, seats, events, tickets, bookings, booking_tickets, payments, outbox").update();
		clearRedis();
	}

	/**
	 * Background jobs also use the database, so one clean run out of several is enough. An action that
	 * does use the database is never clean.
	 */
	protected void assertUsesNoDatabase(Runnable action) {
		var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		try {
			await().untilAsserted(() -> {
				statistics.clear();
				action.run();
				assertThat(statistics.getSessionOpenCount()).isZero();
			});
		}
		finally {
			statistics.setStatisticsEnabled(false);
		}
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
				{"venueId": %d, "name": "Concert", "startsAt": "%s", "ticketPrice": 99.90}"""
			.formatted(venueId, EVENT_START)));
	}

	protected List<Long> ticketIds(long eventId) {
		return jdbc.sql("SELECT id FROM tickets WHERE event_id = ? ORDER BY id")
			.param(eventId)
			.query(Long.class)
			.list();
	}

	protected String userToken(long userId) {
		return "Bearer " + tokens.create(userId, Role.USER);
	}

	protected String adminToken() {
		return "Bearer " + tokens.create(0, Role.ADMIN);
	}

	/** Sends the request as an administrator. */
	protected MvcTestResult post(String path, String json) {
		return mvc.post().uri(path).header("Authorization", adminToken()).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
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
