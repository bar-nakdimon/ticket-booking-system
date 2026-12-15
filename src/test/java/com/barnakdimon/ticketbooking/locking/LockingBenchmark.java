package com.barnakdimon.ticketbooking.locking;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;

import com.barnakdimon.ticketbooking.Concurrently;
import org.junit.jupiter.api.Test;

/**
 * Compares speed. Not part of the normal build, because timings depend on the machine. Run it with:
 * {@code ./mvnw test -Dtest=LockingBenchmark}
 */
class LockingBenchmark extends LockingLab {

	/** Equal to the default connection pool size, so threads do not wait for a connection. */
	private static final int THREADS = 10;

	private static final int ATTEMPTS_PER_THREAD = 500;

	private static final int ROUNDS = 7;

	private record Round(double millis, long winners) {
	}

	@Test
	void compare() throws Exception {
		measure("Same ticket: 10 users compete for each of 500 tickets", true);
		measure("Different tickets: 5000 tickets, one user each", false);
	}

	private void measure(String title, boolean sameTicket) throws Exception {
		Map<HoldStrategy, List<Round>> results = new EnumMap<>(HoldStrategy.class);
		List<HoldStrategy> order = new ArrayList<>(Arrays.asList(HoldStrategy.values()));
		for (int round = 0; round <= ROUNDS; round++) {
			for (HoldStrategy strategy : order) {
				Round result = runRound(strategy, sameTicket);
				if (round > 0) { // round 0 is a warm-up
					results.computeIfAbsent(strategy, key -> new ArrayList<>()).add(result);
				}
			}
			Collections.rotate(order, 1); // no strategy always runs first
		}

		int tickets = sameTicket ? ATTEMPTS_PER_THREAD : THREADS * ATTEMPTS_PER_THREAD;
		System.out.printf("%nBENCH %s%n", title);
		results.forEach((strategy, rounds) -> {
			double[] millis = rounds.stream().mapToDouble(Round::millis).sorted().toArray();
			long mostWinners = rounds.stream().mapToLong(Round::winners).max().orElseThrow();
			System.out.printf("BENCH %-18s median %5.0f ms (min %5.0f, max %5.0f) | sold up to %d of %d tickets%n",
					strategy, millis[millis.length / 2], millis[0], millis[millis.length - 1], mostWinners, tickets);
		});
	}

	private Round runRound(HoldStrategy strategy, boolean sameTicket) throws Exception {
		resetTickets(sameTicket ? ATTEMPTS_PER_THREAD : THREADS * ATTEMPTS_PER_THREAD);
		var nextTicket = new CyclicBarrier(THREADS);
		List<Callable<Long>> users = new ArrayList<>();
		for (int i = 0; i < THREADS; i++) {
			int user = i;
			users.add(() -> {
				long won = 0;
				for (int attempt = 0; attempt < ATTEMPTS_PER_THREAD; attempt++) {
					nextTicket.await(); // in both scenarios, so its cost is the same
					long ticket = 1 + (sameTicket ? attempt : user * ATTEMPTS_PER_THREAD + attempt);
					won += hold(strategy, ticket, NO_PAUSE) ? 1 : 0;
				}
				return won;
			});
		}

		long start = System.nanoTime();
		var outcomes = Concurrently.run(users);
		double millis = (System.nanoTime() - start) / 1_000_000.0;

		long winners = 0;
		for (var outcome : outcomes) {
			if (!outcome.succeeded()) {
				throw new IllegalStateException(strategy + " failed", outcome.error());
			}
			winners += outcome.value();
		}
		return new Round(millis, winners);
	}

}
