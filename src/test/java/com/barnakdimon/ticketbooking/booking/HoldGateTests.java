package com.barnakdimon.ticketbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import com.barnakdimon.ticketbooking.ApiTestSupport;
import com.barnakdimon.ticketbooking.common.ConflictException;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.testcontainers.containers.GenericContainer;

/** Redis together with the real booking flow. */
class HoldGateTests extends ApiTestSupport {

	@Autowired
	private BookingService bookingService;

	@Autowired
	private HoldGate gate;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private GenericContainer<?> redisContainer;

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
	void holdIsMarkedInRedisForTheHoldDuration() {
		bookingService.hold(alice, tickets);

		assertThat(tickets).allSatisfy(id -> assertThat(redis.getExpire(HoldGate.key(id)))
			.isBetween(Duration.ofMinutes(9).toSeconds(), Duration.ofMinutes(10).toSeconds()));
	}

	@Test
	void takenTicketIsRejectedWithoutUsingTheDatabase() {
		bookingService.hold(alice, tickets);
		var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		try {
			statistics.clear();

			assertConflict(bob, tickets.get(0));

			assertThat(statistics.getSessionOpenCount()).isZero();
		}
		finally {
			statistics.setStatisticsEnabled(false);
		}
	}

	@Test
	void rejectedRequestMarksNoneOfItsTickets() {
		bookingService.hold(alice, List.of(tickets.get(1)));

		assertConflict(bob, tickets.get(0), tickets.get(1));

		assertThat(redis.hasKey(HoldGate.key(tickets.get(0)))).isFalse();
	}

	@Test
	void cancellationAndExpiryRemoveTheMarks() {
		long cancelled = bookingService.hold(alice, List.of(tickets.get(0))).id();
		long expired = bookingService.hold(alice, List.of(tickets.get(1))).id();
		jdbc.sql("UPDATE bookings SET expires_at = now() - interval '1 hour' WHERE id = ?").param(expired).update();

		bookingService.cancel(alice, cancelled);
		bookingService.expire(expired);

		assertThat(redis.keys(HoldGate.key(0).replace("0", "*"))).isEmpty();
	}

	@Test
	void marksAreRemovedWhenTheDatabaseRefuses() {
		jdbc.sql("UPDATE tickets SET status = 'SOLD' WHERE id = ?").param(tickets.get(1)).update();

		assertConflict(bob, tickets.get(0), tickets.get(1));

		assertThat(bookingService.hold(bob, List.of(tickets.get(0))).status()).isEqualTo(BookingStatus.HOLD);
	}

	@Test
	void onlyTheOwnerCanRemoveAMark() {
		UUID owner = UUID.randomUUID();
		gate.tryEnter(tickets, owner);

		gate.leave(tickets, UUID.randomUUID());
		assertThat(gate.tryEnter(tickets, UUID.randomUUID())).isFalse();

		gate.leave(tickets, owner);
		assertThat(gate.tryEnter(tickets, UUID.randomUUID())).isTrue();
	}

	@Test
	void losingAllRedisDataDoesNotAllowDoubleBooking() {
		bookingService.hold(alice, tickets);
		clearRedis();

		assertConflict(bob, tickets.get(0));
	}

	/** A paused Redis accepts connections but never answers, which is worse than being down. */
	@Test
	void bookingWorksWhileRedisDoesNotAnswer() {
		var docker = redisContainer.getDockerClient();
		docker.pauseContainerCmd(redisContainer.getContainerId()).exec();
		try {
			long first = bookingService.hold(alice, List.of(tickets.get(0))).id();
			assertConflict(bob, tickets.get(0));
			assertThat(bookingService.pay(alice, first).status()).isEqualTo(BookingStatus.PAID);

			long second = bookingService.hold(alice, List.of(tickets.get(1))).id();
			bookingService.cancel(alice, second);
			assertThat(bookingService.hold(bob, List.of(tickets.get(1))).status()).isEqualTo(BookingStatus.HOLD);

			assertThat(mvc.get().uri("/api/events")).hasStatusOk();
		}
		finally {
			docker.unpauseContainerCmd(redisContainer.getContainerId()).exec();
		}
	}

	private void assertConflict(long userId, Long... ticketIds) {
		assertThatThrownBy(() -> bookingService.hold(userId, List.of(ticketIds))).isInstanceOf(ConflictException.class);
	}

}
