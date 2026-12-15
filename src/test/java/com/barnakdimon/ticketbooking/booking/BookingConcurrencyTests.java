package com.barnakdimon.ticketbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;

import com.barnakdimon.ticketbooking.ApiTestSupport;
import com.barnakdimon.ticketbooking.Concurrently;
import com.barnakdimon.ticketbooking.Concurrently.Outcome;
import com.barnakdimon.ticketbooking.common.ConflictException;
import com.barnakdimon.ticketbooking.events.TicketService;
import com.barnakdimon.ticketbooking.users.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Real threads and real transactions compete for the same rows. Races depend on timing, so the
 * two-sided ones are repeated. A deadlock would appear as an error other than ConflictException.
 * Holds are tested with and without Redis, because Redis would otherwise hide the database's protection.
 */
class BookingConcurrencyTests extends ApiTestSupport {

	@Autowired
	private BookingService bookingService;

	@Autowired
	private BookingPayments bookingPayments;

	@Autowired
	private BookingRepository bookings;

	@Autowired
	private TicketService ticketService;

	@Autowired
	private UserService userService;

	@Autowired
	private TransactionOperations transaction;

	@Autowired
	private BookingProperties properties;

	private long eventId;

	private long user;

	@BeforeEach
	void createEventAndUser() {
		eventId = createEvent(createVenue(6));
		user = createUser("user@example.com");
	}

	/** Whatever happened in the race, tickets and bookings must agree. */
	@AfterEach
	void ticketsMatchTheirBookings() {
		var mismatches = jdbc.sql("""
				SELECT t.id || ' ' || t.status || ' ' || coalesce(string_agg(b.status, ','), 'no active booking')
				FROM tickets t
				LEFT JOIN booking_tickets bt ON bt.ticket_id = t.id
				LEFT JOIN bookings b ON b.id = bt.booking_id AND b.status IN ('HOLD', 'PAID')
				GROUP BY t.id, t.status
				HAVING coalesce(string_agg(b.status, ','), '') <>
					CASE t.status WHEN 'HELD' THEN 'HOLD' WHEN 'SOLD' THEN 'PAID' ELSE '' END
				""").query(String.class).list();

		assertThat(mismatches).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	void onlyOneOfFiftyUsersGetsTheTicket(boolean withRedis) throws Exception {
		BookingService service = withRedis ? bookingService : withoutRedis();
		long ticket = ticketIds(eventId).getFirst();
		List<Callable<BookingResponse>> holds = new ArrayList<>();
		for (int i = 0; i < 50; i++) {
			long competitor = createUser("user" + i + "@example.com");
			holds.add(() -> service.hold(competitor, List.of(ticket)));
		}

		assertOneWinner(Concurrently.run(holds));
	}

	@RepeatedTest(10)
	void overlappingHoldsInOppositeOrderHaveOneWinner() throws Exception {
		holdInOppositeOrders(bookingService);
	}

	@RepeatedTest(10)
	void overlappingHoldsInOppositeOrderDoNotDeadlockWithoutRedis() throws Exception {
		holdInOppositeOrders(withoutRedis());
	}

	private void holdInOppositeOrders(BookingService service) throws Exception {
		List<Long> tickets = ticketIds(eventId);
		List<Long> reversed = new ArrayList<>(tickets);
		Collections.reverse(reversed);
		List<Callable<BookingResponse>> holds = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			// Different users, because requests of one user wait for each other and cannot deadlock.
			long first = createUser("first" + i + "@example.com");
			long second = createUser("second" + i + "@example.com");
			holds.add(() -> service.hold(first, tickets));
			holds.add(() -> service.hold(second, reversed));
		}

		assertOneWinner(Concurrently.run(holds));
	}

	/** Every request is for other tickets, so only the limit can stop them. */
	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	void parallelRequestsCannotPassTheLimitPerUser(boolean withRedis) throws Exception {
		BookingService service = withRedis ? bookingService : withoutRedis();
		List<Callable<BookingResponse>> holds = new ArrayList<>();
		for (long ticket : ticketIds(createEvent(createVenue(20)))) {
			holds.add(() -> service.hold(user, List.of(ticket)));
		}

		var outcomes = Concurrently.run(holds);

		assertThat(outcomes).filteredOn(Outcome::succeeded).hasSize(6);
		assertThat(outcomes).filteredOn(outcome -> !outcome.succeeded())
			.extracting(Outcome::error)
			.hasOnlyElementsOfType(ConflictException.class);
	}

	@RepeatedTest(10)
	void paymentAndCancellationCannotBothSucceed() throws Exception {
		long booking = holdAllTickets();

		assertOneWinner(Concurrently.run(List.of(() -> confirm(booking), () -> bookingService.cancel(user, booking))));
	}

	@RepeatedTest(10)
	void bookingIsPaidOnlyOnce() throws Exception {
		long booking = holdAllTickets();

		assertOneWinner(Concurrently.run(List.of(() -> confirm(booking), () -> confirm(booking))));
	}

	@RepeatedTest(10)
	void expiringTheSameBookingTwiceReleasesItOnce() throws Exception {
		long booking = holdAllTickets();
		clock.advance(Duration.ofMinutes(10));
		Callable<Void> expire = () -> {
			bookingService.expire(booking);
			return null;
		};

		assertThat(Concurrently.run(List.of(expire, expire))).allMatch(Outcome::succeeded);

		assertThat(bookingService.find(user, booking).status()).isEqualTo(BookingStatus.EXPIRED);
	}

	private BookingService withoutRedis() {
		return new BookingService(bookings, ticketService, userService, new OpenGate(), transaction, properties,
				clock);
	}

	/** Confirms a paid booking, and reports a refusal as an exception like the other operations do. */
	private BookingResponse confirm(long bookingId) {
		if (!transaction.execute(status -> bookingPayments.confirm(bookingId))) {
			throw new ConflictException("The booking could not be confirmed");
		}
		return bookingService.find(user, bookingId);
	}

	private long holdAllTickets() {
		return bookingService.hold(user, ticketIds(eventId)).id();
	}

	private static void assertOneWinner(List<Outcome<BookingResponse>> outcomes) {
		assertThat(outcomes).filteredOn(Outcome::succeeded).hasSize(1);
		assertThat(outcomes).filteredOn(outcome -> !outcome.succeeded())
			.extracting(Outcome::error)
			.hasOnlyElementsOfType(ConflictException.class);
	}

}
