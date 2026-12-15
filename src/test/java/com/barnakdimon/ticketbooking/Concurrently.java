package com.barnakdimon.ticketbooking;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Runs actions on separate threads that all start at the same moment. */
public final class Concurrently {

	private static final int TIMEOUT_SECONDS = 60;

	private Concurrently() {
	}

	/** What one action did: {@code error} is null if it succeeded. */
	public record Outcome<T>(T value, Throwable error) {

		public boolean succeeded() {
			return error == null;
		}

	}

	public static <T> List<Outcome<T>> run(List<Callable<T>> actions) throws Exception {
		var start = new CyclicBarrier(actions.size());
		var executor = Executors.newFixedThreadPool(actions.size());
		try {
			List<Future<T>> futures = new ArrayList<>();
			for (Callable<T> action : actions) {
				futures.add(executor.submit(() -> {
					start.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
					return action.call();
				}));
			}
			List<Outcome<T>> outcomes = new ArrayList<>();
			for (Future<T> future : futures) {
				try {
					outcomes.add(new Outcome<>(future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS), null));
				}
				catch (ExecutionException ex) {
					outcomes.add(new Outcome<>(null, ex.getCause()));
				}
			}
			return outcomes;
		}
		finally {
			executor.shutdownNow();
		}
	}

}
