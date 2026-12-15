package com.barnakdimon.ticketbooking.booking;

import java.util.List;

import com.barnakdimon.ticketbooking.security.CurrentUserId;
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
@RequestMapping("/api/bookings")
class BookingController {

	private final BookingService bookingService;

	BookingController(BookingService bookingService) {
		this.bookingService = bookingService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	BookingResponse hold(@CurrentUserId Long userId, @Valid @RequestBody HoldRequest request) {
		return bookingService.hold(userId, request.ticketIds());
	}

	@GetMapping
	List<BookingResponse> findLatest(@CurrentUserId Long userId) {
		return bookingService.findLatest(userId);
	}

	@GetMapping("/{id}")
	BookingResponse find(@CurrentUserId Long userId, @PathVariable long id) {
		return bookingService.find(userId, id);
	}

	@PostMapping("/{id}/cancel")
	BookingResponse cancel(@CurrentUserId Long userId, @PathVariable long id) {
		return bookingService.cancel(userId, id);
	}

}
