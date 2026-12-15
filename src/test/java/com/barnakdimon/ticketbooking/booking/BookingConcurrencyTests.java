package com.barnakdimon.ticketbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;

import com.barnakdimon.ticketbooking.ApiTestSupport;
import com.barnakdimon.ticketbooking.Concurrently;
import com.barnakdimon.ticketbooking.Concurrently.Outcome;
import com.barnakdimon.ticketbooking.common.ConflictException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Real threads and real transactions compete for the same rows. Races depend on timing, so the
 * two-sided ones are repeated. A deadlock would appear as an error other than ConflictException.
 */
class BookingConcurrencyTests extends ApiTestSupport {

	@Autowired
	private BookingService bookingService;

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

	@Test
	void onlyOneOfFiftyUsersGetsTheTicket() throws Exception {
		long ticket = ticketIds(eventId).getFirst();
		List<Callable<BookingResponse>> holds = new ArrayList<>();
		for (int i = 0; i < 50; i++) {
			long competitor = createUser("user" + i + "@example.com");
			holds.add(() -> bookingService.hold(competitor, List.of(ticket)));
		}

		assertOneWinner(Concurrently.run(holds));
	}

	@RepeatedTest(10)
	void overlappingHoldsInOppositeOrderDoNotDeadlock() throws Exception {
		List<Long> tickets = ticketIds(eventId);
		List<Long> reversed = new ArrayList<>(tickets);
		Collections.reverse(reversed);
		List<Callable<BookingResponse>> holds = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			holds.add(() -> bookingService.hold(user, tickets));
			holds.add(() -> bookingService.hold(user, reversed));
		}

		assertOneWinner(Concurrently.run(holds));
	}

	@RepeatedTest(10)
	void paymentAndCancellationCannotBothSucceed() throws Exception {
		long booking = holdAllTickets();

		assertOneWinner(Concurrently.run(List.of(() -> bookingService.pay(user, booking),
				() -> bookingService.cancel(user, booking))));
	}

	@RepeatedTest(10)
	void bookingIsPaidOnlyOnce() throws Exception {
		long booking = holdAllTickets();

		assertOneWinner(Concurrently.run(List.of(() -> bookingService.pay(user, booking),
				() -> bookingService.pay(user, booking))));
	}

	@RepeatedTest(10)
	void expiringTheSameBookingTwiceReleasesItOnce() throws Exception {
		long booking = holdAllTickets();
		jdbc.sql("UPDATE bookings SET expires_at = now() - interval '1 second'").update();
		Callable<Void> expire = () -> {
			bookingService.expire(booking);
			return null;
		};

		assertThat(Concurrently.run(List.of(expire, expire))).allMatch(Outcome::succeeded);

		assertThat(bookingService.find(user, booking).status()).isEqualTo(BookingStatus.EXPIRED);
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
