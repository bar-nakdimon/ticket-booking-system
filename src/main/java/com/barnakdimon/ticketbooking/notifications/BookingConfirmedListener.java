package com.barnakdimon.ticketbooking.notifications;

import com.barnakdimon.ticketbooking.booking.BookingConfirmed;
import com.barnakdimon.ticketbooking.messaging.Topics;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;

/** Writes to the log instead of sending an email. A duplicate message would be logged twice. */
@Component
class BookingConfirmedListener {

	private static final Logger log = LoggerFactory.getLogger(BookingConfirmedListener.class);

	private final ObjectMapper json;

	BookingConfirmedListener(ObjectMapper json) {
		this.json = json;
	}

	@KafkaListener(topics = Topics.BOOKING_CONFIRMED, groupId = "notifications")
	void onBookingConfirmed(String message) {
		var confirmed = json.readValue(message, BookingConfirmed.class);
		log.info("Booking {} confirmed, notifying user {}", confirmed.bookingId(), confirmed.userId());
	}

}
