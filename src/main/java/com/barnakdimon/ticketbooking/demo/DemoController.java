package com.barnakdimon.ticketbooking.demo;

import java.util.List;

import com.barnakdimon.ticketbooking.common.NotFoundException;
import com.barnakdimon.ticketbooking.demo.DemoSetup.DemoUser;
import com.barnakdimon.ticketbooking.events.DemoEvents;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/demo")
@Profile("dev")
class DemoController {

	record DemoResponse(long eventId, List<DemoUser> users) {
	}

	record ResetResponse(long eventId) {
	}

	private final DemoEvents demoEvents;

	DemoController(DemoEvents demoEvents) {
		this.demoEvents = demoEvents;
	}

	@GetMapping
	DemoResponse find() {
		long eventId = demoEvents.findCurrent().orElseThrow(() -> new NotFoundException("There is no demo event"));
		return new DemoResponse(eventId, DemoSetup.USERS);
	}

	/** Starts again with a new event. Nothing is deleted, and the ticket limit counts from zero. */
	@PostMapping("/reset")
	@ResponseStatus(HttpStatus.CREATED)
	ResetResponse reset() {
		return new ResetResponse(demoEvents.create());
	}

}
