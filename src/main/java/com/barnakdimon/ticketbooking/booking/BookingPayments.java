package com.barnakdimon.ticketbooking.booking;

import java.math.BigDecimal;
import java.time.Clock;

import com.barnakdimon.ticketbooking.common.ConflictException;
import com.barnakdimon.ticketbooking.common.NotFoundException;
import com.barnakdimon.ticketbooking.events.TicketService;
import com.barnakdimon.ticketbooking.messaging.Outbox;
import com.barnakdimon.ticketbooking.messaging.Topics;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** What the payments module may ask of bookings. */
@Service
public class BookingPayments {

	private final BookingRepository bookings;

	private final TicketService ticketService;

	private final Outbox outbox;

	private final Clock clock;

	BookingPayments(BookingRepository bookings, TicketService ticketService, Outbox outbox, Clock clock) {
		this.bookings = bookings;
		this.ticketService = ticketService;
		this.outbox = outbox;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public void requireOwner(long userId, long bookingId) {
		if (bookings.findByIdAndUserId(bookingId, userId).isEmpty()) {
			throw new NotFoundException("Booking " + bookingId + " not found");
		}
	}

	@Transactional(readOnly = true)
	public BigDecimal amountToPay(long bookingId) {
		Booking booking = bookings.findById(bookingId).orElseThrow();
		if (!isOnHold(booking)) {
			throw new ConflictException("Booking " + bookingId + " is no longer on hold");
		}
		return ticketService.totalPrice(booking.getTicketIds());
	}

	@Transactional(readOnly = true)
	public boolean canBePaid(long bookingId) {
		return isOnHold(bookings.findById(bookingId).orElseThrow());
	}

	/**
	 * Marks the booking as paid and its tickets as sold, in the caller's transaction.
	 * @return false if the booking expired or was cancelled, in which case nothing changes
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public boolean confirm(long bookingId) {
		if (bookings.markPaid(bookingId, clock.instant()) == 0) {
			return false;
		}
		Booking booking = bookings.findById(bookingId).orElseThrow();
		ticketService.sell(booking.getTicketIds());
		outbox.add(Topics.BOOKING_CONFIRMED, bookingId, new BookingConfirmed(bookingId, booking.getUserId()));
		return true;
	}

	private boolean isOnHold(Booking booking) {
		return booking.getStatus() == BookingStatus.HOLD && booking.getExpiresAt().isAfter(clock.instant());
	}

}
