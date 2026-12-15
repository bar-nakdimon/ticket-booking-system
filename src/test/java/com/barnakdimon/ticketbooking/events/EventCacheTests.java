package com.barnakdimon.ticketbooking.events;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import com.barnakdimon.ticketbooking.ApiTestSupport;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class EventCacheTests extends ApiTestSupport {

	@Autowired
	private EventService eventService;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Test
	void repeatedReadsReturnTheSameDataWithoutUsingTheDatabase() {
		long eventId = createEvent(createVenue(3));
		var events = eventService.findAll();
		var tickets = eventService.findTickets(eventId);
		var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		try {
			statistics.clear();

			assertThat(eventService.findAll()).isEqualTo(events).hasSize(1);
			assertThat(eventService.findTickets(eventId)).isEqualTo(tickets).hasSize(3);

			assertThat(statistics.getSessionOpenCount()).isZero();
		}
		finally {
			statistics.setStatisticsEnabled(false);
		}
	}

	/** Repeated because a cache write that finishes in the background fails only sometimes. */
	@Test
	void newEventAppearsImmediately() {
		long venueId = createVenue(1);

		for (int count = 1; count <= 100; count++) {
			createEvent(venueId);
			assertThat(eventService.findAll()).hasSize(count);
		}
	}

	@Test
	void ticketsAreCachedForTwoSecondsAtMost() {
		long eventId = createEvent(createVenue(1));
		eventService.findTickets(eventId);

		assertThat(redis.getExpire("tickets::" + eventId, TimeUnit.MILLISECONDS))
			.isBetween(1L, Duration.ofSeconds(2).toMillis());
	}

}
