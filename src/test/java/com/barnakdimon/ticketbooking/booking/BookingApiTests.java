package com.barnakdimon.ticketbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import com.barnakdimon.ticketbooking.ApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class BookingApiTests extends ApiTestSupport {

	private static final Duration HOLD_DURATION = Duration.ofMinutes(10);

	@Autowired
	private BookingExpiryJob expiryJob;

	private long alice;

	private long bob;

	private List<Long> tickets;

	@BeforeEach
	void createUsersAndEvent() {
		alice = createUser("alice@example.com");
		bob = createUser("bob@example.com");
		tickets = ticketIds(createEvent(createVenue(3)));
	}

	@Test
	void holdsAndPaysForTickets() {
		var held = hold(alice, tickets.get(0), tickets.get(1));

		assertThat(held).hasStatus(HttpStatus.CREATED).bodyJson().extractingPath("$.status").isEqualTo("HOLD");
		assertThat(ticketStatuses()).containsExactly("HELD", "HELD", "AVAILABLE");

		assertThat(action(alice, id(held), "pay")).hasStatus(HttpStatus.ACCEPTED)
			.bodyJson()
			.extractingPath("$.status")
			.isEqualTo("PENDING");

		awaitPaid(id(held));
		assertThat(ticketStatuses()).containsExactly("SOLD", "SOLD", "AVAILABLE");
	}

	@Test
	void rejectsTicketHeldBySomeoneElse() {
		hold(alice, tickets.get(0));

		assertThat(hold(bob, tickets.get(0))).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void holdsNothingWhenOneTicketIsTaken() {
		hold(alice, tickets.get(1));

		assertThat(hold(bob, tickets.get(0), tickets.get(1))).hasStatus(HttpStatus.CONFLICT);

		assertThat(ticketStatuses()).containsExactly("AVAILABLE", "HELD", "AVAILABLE");
		assertThat(jdbc.sql("SELECT count(*) FROM bookings").query(Long.class).single()).isEqualTo(1);
	}

	@Test
	void cancellingReleasesTicketsForOthers() {
		long bookingId = id(hold(alice, tickets.get(0)));

		assertThat(action(alice, bookingId, "cancel")).hasStatusOk()
			.bodyJson()
			.extractingPath("$.status")
			.isEqualTo("CANCELLED");

		assertThat(hold(bob, tickets.get(0))).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void finishedBookingCannotChangeAgain() {
		long paid = id(hold(alice, tickets.get(0)));
		action(alice, paid, "pay");
		awaitPaid(paid);
		long cancelled = id(hold(alice, tickets.get(1)));
		action(alice, cancelled, "cancel");

		assertThat(action(alice, paid, "cancel")).hasStatus(HttpStatus.CONFLICT);
		assertThat(action(alice, cancelled, "pay")).hasStatus(HttpStatus.CONFLICT);
		assertThat(ticketStatuses()).containsExactly("SOLD", "AVAILABLE", "AVAILABLE");
	}

	@Test
	void holdCanBePaidUntilJustBeforeItExpires() {
		long bookingId = id(hold(alice, tickets.get(0)));
		clock.advance(HOLD_DURATION.minusSeconds(30));

		expiryJob.expireHolds();

		assertThat(action(alice, bookingId, "pay")).hasStatus(HttpStatus.ACCEPTED);
		awaitPaid(bookingId);
	}

	@Test
	void expiredHoldCannotBePaidEvenBeforeTheJobRuns() {
		long bookingId = id(hold(alice, tickets.get(0)));
		clock.advance(HOLD_DURATION);

		assertThat(action(alice, bookingId, "pay")).hasStatus(HttpStatus.CONFLICT);
		assertThat(ticketStatuses()).containsExactly("HELD", "AVAILABLE", "AVAILABLE");
	}

	@Test
	void expiryJobReleasesOnlyExpiredHolds() {
		long expired = id(hold(alice, tickets.get(0)));
		long paid = id(hold(alice, tickets.get(2)));
		action(alice, paid, "pay");
		awaitPaid(paid);
		clock.advance(HOLD_DURATION);
		long active = id(hold(alice, tickets.get(1)));

		expiryJob.expireHolds();

		assertThat(find(alice, expired)).bodyJson().extractingPath("$.status").isEqualTo("EXPIRED");
		assertThat(find(alice, active)).bodyJson().extractingPath("$.status").isEqualTo("HOLD");
		assertThat(find(alice, paid)).bodyJson().extractingPath("$.status").isEqualTo("PAID");
		assertThat(ticketStatuses()).containsExactly("AVAILABLE", "HELD", "SOLD");
		assertThat(hold(bob, tickets.get(0))).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void limitsTicketsPerUserAndEvent() {
		List<Long> many = ticketIds(createEvent(createVenue(9)));
		long paid = id(hold(alice, many.get(0), many.get(1), many.get(2)));
		action(alice, paid, "pay");
		awaitPaid(paid);
		long cancelled = id(hold(alice, many.get(3), many.get(4), many.get(5)));

		assertThat(hold(alice, many.get(6))).hasStatus(HttpStatus.CONFLICT)
			.bodyJson()
			.extractingPath("$.detail")
			.isEqualTo("You can have up to 6 tickets for one event");
		assertThat(hold(bob, many.get(6))).hasStatus(HttpStatus.CREATED); // the refused ticket is free again
		assertThat(hold(alice, tickets.get(0))).hasStatus(HttpStatus.CREATED); // another event

		action(alice, cancelled, "cancel");
		assertThat(hold(alice, many.get(3), many.get(4), many.get(5), many.get(7))).hasStatus(HttpStatus.CONFLICT);
		assertThat(hold(alice, many.get(3), many.get(4), many.get(5))).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void expiredHoldDoesNotCountEvenBeforeTheJobRuns() {
		List<Long> many = ticketIds(createEvent(createVenue(7)));
		hold(alice, many.subList(0, 6).toArray(Long[]::new));
		assertThat(hold(alice, many.get(6))).hasStatus(HttpStatus.CONFLICT);

		clock.advance(HOLD_DURATION);

		assertThat(hold(alice, many.get(6))).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void listsOnlyTheUsersOwnBookingsNewestFirst() {
		long first = id(hold(alice, tickets.get(0)));
		hold(bob, tickets.get(1));
		long last = id(hold(alice, tickets.get(2)));
		action(alice, first, "cancel");

		var result = mvc.get().uri("/api/bookings").header("Authorization", userToken(alice)).exchange();

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.length()").isEqualTo(2);
		assertThat(result).bodyJson().extractingPath("$[0].id").isEqualTo((int) last);
		assertThat(result).bodyJson().extractingPath("$[0].ticketIds[0]").isEqualTo(tickets.get(2).intValue());
		assertThat(result).bodyJson().extractingPath("$[1].id").isEqualTo((int) first);
		assertThat(result).bodyJson().extractingPath("$[1].status").isEqualTo("CANCELLED");
	}

	@Test
	void hidesBookingsOfOtherUsers() {
		long bookingId = id(hold(alice, tickets.get(0)));

		assertThat(find(bob, bookingId)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(action(bob, bookingId, "pay")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(action(bob, bookingId, "cancel")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(ticketStatuses()).containsExactly("HELD", "AVAILABLE", "AVAILABLE");
	}

	@Test
	void rejectsTicketsFromDifferentEvents() {
		long otherTicket = ticketIds(createEvent(createVenue(1))).get(0);

		assertThat(hold(alice, tickets.get(0), otherTicket)).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(ticketStatuses()).containsOnly("AVAILABLE");
	}

	@Test
	void rejectsTicketsForEventThatHasStarted() {
		clock.moveTo(EVENT_START);

		assertThat(hold(alice, tickets.get(0))).hasStatus(HttpStatus.CONFLICT);
		assertThat(ticketStatuses()).containsOnly("AVAILABLE");
	}

	@Test
	void rejectsMissingInput() {
		assertThat(hold(alice)).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(hold(alice, 999_999L)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(hold(999_999L, tickets.get(0))).hasStatus(HttpStatus.NOT_FOUND);
	}

	private MvcTestResult hold(long userId, Long... ticketIds) {
		return mvc.post()
			.uri("/api/bookings")
			.header("Authorization", userToken(userId))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"ticketIds\": " + Arrays.toString(ticketIds) + "}")
			.exchange();
	}

	private MvcTestResult find(long userId, long bookingId) {
		return mvc.get().uri("/api/bookings/{id}", bookingId).header("Authorization", userToken(userId)).exchange();
	}

	private MvcTestResult action(long userId, long bookingId, String action) {
		return mvc.post().uri("/api/bookings/{id}/{action}", bookingId, action)
			.header("Authorization", userToken(userId))
			.header("Idempotency-Key", UUID.randomUUID())
			.exchange();
	}

	private void awaitPaid(long bookingId) {
		await().untilAsserted(() -> assertThat(find(alice, bookingId)).bodyJson()
			.extractingPath("$.status")
			.isEqualTo("PAID"));
	}

	private List<String> ticketStatuses() {
		return tickets.stream()
			.map(id -> jdbc.sql("SELECT status FROM tickets WHERE id = ?").param(id).query(String.class).single())
			.toList();
	}

}
