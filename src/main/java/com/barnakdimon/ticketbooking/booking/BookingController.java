package com.barnakdimon.ticketbooking.booking;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** X-User-Id is a temporary, insecure stand-in for the logged-in user. Stage 6 replaces it with JWT. */
@RestController
@RequestMapping("/api/bookings")
class BookingController {

	private static final String USER_HEADER = "X-User-Id";

	private final BookingService bookingService;

	BookingController(BookingService bookingService) {
		this.bookingService = bookingService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	BookingResponse hold(@RequestHeader(USER_HEADER) long userId, @Valid @RequestBody HoldRequest request) {
		return bookingService.hold(userId, request.ticketIds());
	}

	@GetMapping("/{id}")
	BookingResponse find(@RequestHeader(USER_HEADER) long userId, @PathVariable long id) {
		return bookingService.find(userId, id);
	}

	@PostMapping("/{id}/pay")
	BookingResponse pay(@RequestHeader(USER_HEADER) long userId, @PathVariable long id) {
		return bookingService.pay(userId, id);
	}

	@PostMapping("/{id}/cancel")
	BookingResponse cancel(@RequestHeader(USER_HEADER) long userId, @PathVariable long id) {
		return bookingService.cancel(userId, id);
	}

}
