package com.barnakdimon.ticketbooking.events;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** The event on the demo page. It is created through the same services as any other event. */
@Component
@Profile("dev")
public class DemoEvents {

	private static final String VENUE = "Demo Arena";

	private final VenueService venueService;

	private final EventService eventService;

	private final VenueRepository venues;

	private final EventRepository events;

	private final Clock clock;

	DemoEvents(VenueService venueService, EventService eventService, VenueRepository venues, EventRepository events,
			Clock clock) {
		this.venueService = venueService;
		this.eventService = eventService;
		this.venues = venues;
		this.events = events;
		this.clock = clock;
	}

	/** The newest demo event that has not started yet. */
	public Optional<Long> findCurrent() {
		return events.findFirstByVenueNameAndStartsAtAfterOrderByIdDesc(VENUE, clock.instant()).map(Event::getId);
	}

	/** @return the id of a new event with 60 available seats */
	public long create() {
		long venueId = venues.findFirstByNameOrderById(VENUE).map(Venue::getId).orElseGet(this::createVenue);
		Instant startsAt = clock.instant().truncatedTo(ChronoUnit.DAYS).plus(Duration.ofDays(90)).plus(Duration.ofHours(18));
		return eventService.create(new CreateEventRequest(venueId, "Neon Nights Live", startsAt, new BigDecimal("199")))
			.id();
	}

	private long createVenue() {
		var section = new CreateVenueRequest.Section("Floor", 6, 10);
		return venueService.create(new CreateVenueRequest(VENUE, "Tel Aviv", List.of(section))).id();
	}

}
