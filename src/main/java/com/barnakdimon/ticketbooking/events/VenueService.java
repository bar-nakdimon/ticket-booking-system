package com.barnakdimon.ticketbooking.events;

import com.barnakdimon.ticketbooking.common.InvalidRequestException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class VenueService {

	private final VenueRepository venues;

	VenueService(VenueRepository venues) {
		this.venues = venues;
	}

	@Transactional
	VenueResponse create(CreateVenueRequest request) {
		long distinctNames = request.sections().stream().map(CreateVenueRequest.Section::name).distinct().count();
		if (distinctNames != request.sections().size()) {
			throw new InvalidRequestException("Section names must be unique within a venue");
		}

		Venue venue = venues.save(new Venue(request.name(), request.city()));
		int seatCount = 0;
		for (var section : request.sections()) {
			seatCount += venues.createSeats(venue.getId(), section.name(), section.rows(), section.seatsPerRow());
		}
		return new VenueResponse(venue.getId(), venue.getName(), venue.getCity(), seatCount);
	}

}
