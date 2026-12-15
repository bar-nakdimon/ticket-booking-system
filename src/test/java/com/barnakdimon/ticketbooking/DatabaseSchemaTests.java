package com.barnakdimon.ticketbooking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** Checks the rules that PostgreSQL itself enforces. Each test is rolled back. */
@IntegrationTest
@Transactional
class DatabaseSchemaTests {

	@Autowired
	private JdbcClient jdbc;

	private long venueId;

	private long seatId;

	private long eventId;

	@BeforeEach
	void createEventWithOneSeat() {
		venueId = insert("INSERT INTO venues (name, city) VALUES ('Main Hall', 'Tel Aviv') RETURNING id");
		seatId = insert("INSERT INTO seats (venue_id, section, row_label, seat_number) VALUES (?, 'A', '1', 1) RETURNING id",
				venueId);
		eventId = createEvent();
	}

	@Test
	void flywayCreatesAllTables() {
		var tables = jdbc.sql("SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'")
			.query(String.class)
			.list();

		assertThat(tables).containsExactlyInAnyOrder("users", "venues", "seats", "events", "tickets", "bookings",
				"booking_tickets", "payments", "outbox", "flyway_schema_history");
	}

	@Test
	void newTicketIsAvailable() {
		long ticketId = createTicket(eventId);

		assertThat(ticketStatus(ticketId)).isEqualTo("AVAILABLE");
	}

	@Test
	void rejectsSecondTicketForSameSeatAtSameEvent() {
		createTicket(eventId);

		assertThatThrownBy(() -> createTicket(eventId)).isInstanceOf(DuplicateKeyException.class)
			.hasMessageContaining("uq_tickets_event_seat");
	}

	@Test
	void allowsSameSeatAtDifferentEvents() {
		long first = createTicket(eventId);
		long second = createTicket(createEvent());

		assertThat(first).isNotEqualTo(second);
	}

	@Test
	void rejectsUnknownTicketStatus() {
		long ticketId = createTicket(eventId);

		assertThatThrownBy(() -> jdbc.sql("UPDATE tickets SET status = 'LOST' WHERE id = ?").param(ticketId).update())
			.isInstanceOf(DataIntegrityViolationException.class)
			.hasMessageContaining("ck_tickets_status");
	}

	@Test
	void rejectsUnknownBookingStatus() {
		long bookingId = createBooking(createUser("user@example.com"));

		assertThatThrownBy(() -> jdbc.sql("UPDATE bookings SET status = 'LOST' WHERE id = ?").param(bookingId).update())
			.isInstanceOf(DataIntegrityViolationException.class)
			.hasMessageContaining("ck_bookings_status");
	}

	@Test
	void keepsBookingHistoryWhenTicketIsBookedAgain() {
		long ticketId = createTicket(eventId);
		long userId = createUser("user@example.com");
		linkTicket(createBooking(userId), ticketId);
		linkTicket(createBooking(userId), ticketId);

		var bookings = jdbc.sql("SELECT count(*) FROM booking_tickets WHERE ticket_id = ?")
			.param(ticketId)
			.query(Long.class)
			.single();
		assertThat(bookings).isEqualTo(2);
	}

	@Test
	void rejectsReusedPaymentIdempotencyKey() {
		long userId = createUser("user@example.com");
		createPayment(createBooking(userId), "key-1");
		long otherBooking = createBooking(userId);

		assertThatThrownBy(() -> createPayment(otherBooking, "key-1")).isInstanceOf(DuplicateKeyException.class)
			.hasMessageContaining("uq_payments_idempotency_key");
	}

	@Test
	void allowsOnlyOneActivePaymentPerBooking() {
		long bookingId = createBooking(createUser("user@example.com"));
		long failed = createPayment(bookingId, "key-1");
		jdbc.sql("UPDATE payments SET status = 'FAILED' WHERE id = ?").param(failed).update();
		createPayment(bookingId, "key-2");

		assertThatThrownBy(() -> createPayment(bookingId, "key-3")).isInstanceOf(DuplicateKeyException.class)
			.hasMessageContaining("uq_payments_active_booking");
	}

	@Test
	void rejectsSameEmailInDifferentCase() {
		createUser("user@example.com");

		assertThatThrownBy(() -> createUser("User@Example.com")).isInstanceOf(DuplicateKeyException.class)
			.hasMessageContaining("uq_users_email");
	}

	private long createEvent() {
		return insert("INSERT INTO events (venue_id, name, starts_at) VALUES (?, 'Concert', now()) RETURNING id",
				venueId);
	}

	private long createTicket(long forEventId) {
		return insert("INSERT INTO tickets (event_id, seat_id, price) VALUES (?, ?, 100) RETURNING id", forEventId,
				seatId);
	}

	private long createUser(String email) {
		return insert("INSERT INTO users (email, password_hash) VALUES (?, 'hash') RETURNING id", email);
	}

	private long createBooking(long userId) {
		return insert("INSERT INTO bookings (user_id, expires_at) VALUES (?, now() + interval '10 minutes') RETURNING id",
				userId);
	}

	private void linkTicket(long bookingId, long ticketId) {
		jdbc.sql("INSERT INTO booking_tickets (booking_id, ticket_id) VALUES (?, ?)")
			.params(bookingId, ticketId)
			.update();
	}

	private long createPayment(long bookingId, String key) {
		return insert("INSERT INTO payments (booking_id, idempotency_key, amount) VALUES (?, ?, 100) RETURNING id",
				bookingId, key);
	}

	private String ticketStatus(long ticketId) {
		return jdbc.sql("SELECT status FROM tickets WHERE id = ?").param(ticketId).query(String.class).single();
	}

	private long insert(String sql, Object... params) {
		return jdbc.sql(sql).params(params).query(Long.class).single();
	}

}
