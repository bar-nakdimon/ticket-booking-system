package com.barnakdimon.ticketbooking.booking;

import java.time.Instant;
import java.util.List;

record BookingResponse(long id, BookingStatus status, Instant expiresAt, List<Long> ticketIds) {

	static BookingResponse from(Booking booking) {
		return withStatus(booking, booking.getStatus());
	}

	static BookingResponse withStatus(Booking booking, BookingStatus status) {
		return new BookingResponse(booking.getId(), status, booking.getExpiresAt(), booking.getTicketIds());
	}

}
