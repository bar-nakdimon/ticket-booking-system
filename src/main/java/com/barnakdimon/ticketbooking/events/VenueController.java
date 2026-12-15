package com.barnakdimon.ticketbooking.events;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/venues")
class VenueController {

	private final VenueService venueService;

	VenueController(VenueService venueService) {
		this.venueService = venueService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	VenueResponse create(@Valid @RequestBody CreateVenueRequest request) {
		return venueService.create(request);
	}

}
