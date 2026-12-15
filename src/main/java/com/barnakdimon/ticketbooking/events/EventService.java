package com.barnakdimon.ticketbooking.events;

import java.util.List;

import com.barnakdimon.ticketbooking.common.NotFoundException;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class EventService {

	private final EventRepository events;

	private final VenueRepository venues;

	private final TicketRepository tickets;

	EventService(EventRepository events, VenueRepository venues, TicketRepository tickets) {
		this.events = events;
		this.venues = venues;
		this.tickets = tickets;
	}

	/** Creates the event together with one available ticket for every seat in the venue. */
	@Transactional
	@CacheEvict(cacheNames = EventCacheConfig.EVENTS, key = "'all'")
	public EventResponse create(CreateEventRequest request) {
		Venue venue = venues.findById(request.venueId())
			.orElseThrow(() -> new NotFoundException("Venue " + request.venueId() + " not found"));
		Event event = events.save(new Event(venue, request.name(), request.startsAt()));
		tickets.createForEvent(event.getId(), request.ticketPrice());
		return EventResponse.from(event);
	}

	@Transactional(readOnly = true)
	@Cacheable(cacheNames = EventCacheConfig.EVENTS, key = "'all'")
	public List<EventResponse> findAll() {
		return events.findAllWithVenue().stream().map(EventResponse::from).toList();
	}

	/** May be up to two seconds old. Holding a ticket always checks the real status. */
	@Transactional(readOnly = true)
	@Cacheable(cacheNames = EventCacheConfig.TICKETS, key = "#eventId")
	public List<TicketResponse> findTickets(long eventId) {
		if (!events.existsById(eventId)) {
			throw new NotFoundException("Event " + eventId + " not found");
		}
		return tickets.findByEvent(eventId);
	}

}
