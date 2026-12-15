package com.barnakdimon.ticketbooking.locking;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;

import com.barnakdimon.ticketbooking.Concurrently;
import com.barnakdimon.ticketbooking.Concurrently.Outcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class HoldStrategyTests extends LockingLab {

	@Test
	void naiveApproachSellsTheSameTicketTwice() throws Exception {
		assertThat(winnersWhenBothReadBeforeEitherWrites(HoldStrategy.NAIVE)).isEqualTo(2);
	}

	@Test
	void optimisticLockingRejectsTheSecondWriter() throws Exception {
		assertThat(winnersWhenBothReadBeforeEitherWrites(HoldStrategy.OPTIMISTIC)).isEqualTo(1);
	}

	@ParameterizedTest
	@EnumSource(mode = EnumSource.Mode.EXCLUDE, names = "NAIVE")
	void safeApproachesHaveOneWinnerAmongFifty(HoldStrategy strategy) throws Exception {
		resetTickets(1);

		assertThat(winners(Collections.nCopies(50, () -> hold(strategy, 1, NO_PAUSE)))).isEqualTo(1);
	}

	/** The barrier makes the race certain: nobody writes until both have seen AVAILABLE. */
	private long winnersWhenBothReadBeforeEitherWrites(HoldStrategy strategy) throws Exception {
		resetTickets(1);
		var bothHaveRead = new CyclicBarrier(2);
		Runnable waitForTheOther = () -> {
			try {
				bothHaveRead.await(10, TimeUnit.SECONDS);
			}
			catch (Exception ex) {
				throw new IllegalStateException(ex);
			}
		};
		return winners(Collections.nCopies(2, () -> hold(strategy, 1, waitForTheOther)));
	}

	private static long winners(List<Callable<Boolean>> holds) throws Exception {
		var outcomes = Concurrently.run(holds);
		assertThat(outcomes).allMatch(Outcome::succeeded);
		return outcomes.stream().filter(Outcome::value).count();
	}

}
