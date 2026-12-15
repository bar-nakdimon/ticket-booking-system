package com.barnakdimon.ticketbooking.booking;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;

import com.barnakdimon.ticketbooking.ApiTestSupport;
import com.barnakdimon.ticketbooking.Concurrently;
import com.barnakdimon.ticketbooking.common.ConflictException;
import com.barnakdimon.ticketbooking.events.TicketService;
import com.barnakdimon.ticketbooking.users.UserService;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Measures what Redis changes. Not part of the normal build. Run it with:
 * {@code ./mvnw test -Dtest=HoldGateBenchmark}
 */
@TestPropertySource(properties = "messaging.outbox-interval=1h") // would add to the database sessions
class HoldGateBenchmark extends ApiTestSupport {

	private static final int THREADS = 50;

	private static final int ATTEMPTS_PER_THREAD = 100;

	private static final int ROUNDS = 5;

	@Autowired
	private BookingService withRedis;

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

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Test
	void compare() throws Exception {
		var withoutRedis = new BookingService(bookings, ticketService, userService, new OpenGate(), transaction,
				properties, Clock.systemUTC());
		long user = createUser("user@example.com");
		List<Long> competitors = new ArrayList<>(); // requests of one user would wait for each other
		for (int i = 0; i < THREADS; i++) {
			competitors.add(createUser("user" + i + "@example.com"));
		}
		List<Long> taken = List.of(ticketIds(createEvent(createVenue(1))).getFirst());
		withRedis.hold(user, taken);

		double[][] rejected = new double[2][ROUNDS];
		double[][] successful = new double[2][ROUNDS];
		long[] sessions = new long[2];
		var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		for (int round = -1; round < ROUNDS; round++) { // round -1 is a warm-up
			for (int i = 0; i < 2; i++) {
				int option = (round + 1 + i) % 2; // alternate which one runs first
				BookingService service = option == 0 ? withoutRedis : withRedis;
				statistics.clear();
				double rejectedMillis = time(() -> rejectedHolds(service, competitors, taken));
				sessions[option] = statistics.getSessionOpenCount();
				double successfulMillis = time(() -> holdAndCancel(service, user));
				if (round >= 0) {
					rejected[option][round] = rejectedMillis;
					successful[option][round] = successfulMillis;
				}
			}
		}
		statistics.setStatisticsEnabled(false);

		for (int option = 0; option < 2; option++) {
			System.out.printf("BENCH %-13s | %d rejected holds: %s, %d database sessions | 200 hold+cancel: %s%n",
					option == 0 ? "without Redis" : "with Redis", THREADS * ATTEMPTS_PER_THREAD,
					summary(rejected[option]), sessions[option], summary(successful[option]));
		}
	}

	private Void rejectedHolds(BookingService service, List<Long> users, List<Long> taken) throws Exception {
		List<Callable<Void>> attempts = new ArrayList<>();
		for (long user : users) {
			attempts.add(() -> {
				for (int i = 0; i < ATTEMPTS_PER_THREAD; i++) {
					try {
						service.hold(user, taken);
						throw new IllegalStateException("The ticket was already taken");
					}
					catch (ConflictException expected) {
						// every attempt must be rejected
					}
				}
				return null;
			});
		}
		for (var outcome : Concurrently.run(attempts)) {
			if (!outcome.succeeded()) {
				throw new IllegalStateException(outcome.error());
			}
		}
		return null;
	}

	private Void holdAndCancel(BookingService service, long user) {
		List<Long> free = List.of(ticketIds(createEvent(createVenue(1))).getFirst());
		for (int i = 0; i < 200; i++) {
			service.cancel(user, service.hold(user, free).id());
		}
		return null;
	}

	private static double time(Callable<Void> action) throws Exception {
		long start = System.nanoTime();
		action.call();
		return (System.nanoTime() - start) / 1_000_000.0;
	}

	private static String summary(double[] millis) {
		double[] sorted = millis.clone();
		Arrays.sort(sorted);
		return "median %.0f ms (min %.0f, max %.0f)".formatted(sorted[sorted.length / 2], sorted[0],
				sorted[sorted.length - 1]);
	}

}
