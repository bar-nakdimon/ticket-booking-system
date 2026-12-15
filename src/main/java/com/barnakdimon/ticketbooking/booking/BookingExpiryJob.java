package com.barnakdimon.ticketbooking.booking;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Releases the tickets of bookings that were not paid in time. */
@Component
class BookingExpiryJob {

	private static final Logger log = LoggerFactory.getLogger(BookingExpiryJob.class);

	private final BookingService bookingService;

	BookingExpiryJob(BookingService bookingService) {
		this.bookingService = bookingService;
	}

	/** Each booking expires in its own transaction, so one failure does not block the rest. */
	@Scheduled(initialDelayString = "${booking.expiry-interval}", fixedDelayString = "${booking.expiry-interval}")
	void expireHolds() {
		for (long bookingId : bookingService.findExpiredHoldIds()) {
			try {
				bookingService.expire(bookingId);
			}
			catch (RuntimeException ex) {
				log.error("Could not expire booking {}", bookingId, ex);
			}
		}
	}

}
