package com.barnakdimon.ticketbooking.events;

import java.time.Instant;

record EventResponse(long id, String name, Instant startsAt, String venueName, String city) {

	static EventResponse from(Event event) {
		return new EventResponse(event.getId(), event.getName(), event.getStartsAt(), event.getVenue().getName(),
				event.getVenue().getCity());
	}

}
