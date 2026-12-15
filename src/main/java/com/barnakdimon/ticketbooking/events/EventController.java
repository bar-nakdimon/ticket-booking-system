package com.barnakdimon.ticketbooking.events;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/events")
class EventController {

	private final EventService eventService;

	EventController(EventService eventService) {
		this.eventService = eventService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	EventResponse create(@Valid @RequestBody CreateEventRequest request) {
		return eventService.create(request);
	}

	@GetMapping
	List<EventResponse> findAll() {
		return eventService.findAll();
	}

	@GetMapping("/{id}/tickets")
	List<TicketResponse> findTickets(@PathVariable long id) {
		return eventService.findTickets(id);
	}

}
