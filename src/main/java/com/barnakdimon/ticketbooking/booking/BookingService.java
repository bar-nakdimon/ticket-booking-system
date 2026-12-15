package com.barnakdimon.ticketbooking.booking;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;

import com.barnakdimon.ticketbooking.common.ConflictException;
import com.barnakdimon.ticketbooking.common.InvalidRequestException;
import com.barnakdimon.ticketbooking.common.NotFoundException;
import com.barnakdimon.ticketbooking.events.TicketService;
import com.barnakdimon.ticketbooking.users.UserService;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Each public method is one transaction: the booking and its tickets change together or not at all. */
@Service
@EnableConfigurationProperties(BookingProperties.class)
class BookingService {

	private final BookingRepository bookings;

	private final TicketService ticketService;

	private final UserService userService;

	private final BookingProperties properties;

	private final Clock clock;

	BookingService(BookingRepository bookings, TicketService ticketService, UserService userService,
			BookingProperties properties, Clock clock) {
		this.bookings = bookings;
		this.ticketService = ticketService;
		this.userService = userService;
		this.properties = properties;
		this.clock = clock;
	}

	@Transactional
	public BookingResponse hold(long userId, List<Long> ticketIds) {
		if (ticketIds.size() > properties.maxTickets()) {
			throw new InvalidRequestException("A booking can include up to " + properties.maxTickets() + " tickets");
		}
		if (new HashSet<>(ticketIds).size() != ticketIds.size()) {
			throw new InvalidRequestException("The same ticket was requested more than once");
		}
		userService.requireExists(userId);

		ticketService.hold(ticketIds);
		Instant expiresAt = clock.instant().plus(properties.holdDuration());
		return BookingResponse.from(bookings.save(new Booking(userId, expiresAt, ticketIds)));
	}

	@Transactional(readOnly = true)
	public BookingResponse find(long userId, long bookingId) {
		return BookingResponse.from(findOwned(userId, bookingId));
	}

	/** Payment is simulated and always succeeds. Stage 5 replaces this with a payment event. */
	@Transactional
	public BookingResponse pay(long userId, long bookingId) {
		Booking booking = findOwned(userId, bookingId);
		if (bookings.markPaid(bookingId, clock.instant()) == 0) {
			throw new ConflictException("Booking " + bookingId + " is no longer on hold");
		}
		ticketService.sell(booking.getTicketIds());
		return BookingResponse.withStatus(booking, BookingStatus.PAID);
	}

	@Transactional
	public BookingResponse cancel(long userId, long bookingId) {
		Booking booking = findOwned(userId, bookingId);
		if (bookings.markCancelled(bookingId) == 0) {
			throw new ConflictException("Booking " + bookingId + " is no longer on hold");
		}
		ticketService.release(booking.getTicketIds());
		return BookingResponse.withStatus(booking, BookingStatus.CANCELLED);
	}

	@Transactional(readOnly = true)
	public List<Long> findExpiredHoldIds() {
		return bookings.findExpiredHoldIds(clock.instant());
	}

	/** Does nothing if the booking was paid or cancelled in the meantime. */
	@Transactional
	public void expire(long bookingId) {
		if (bookings.markExpired(bookingId, clock.instant()) == 1) {
			ticketService.release(bookings.findById(bookingId).orElseThrow().getTicketIds());
		}
	}

	/** Someone else's booking looks the same as a missing one, so its existence is not revealed. */
	private Booking findOwned(long userId, long bookingId) {
		return bookings.findByIdAndUserId(bookingId, userId)
			.orElseThrow(() -> new NotFoundException("Booking " + bookingId + " not found"));
	}

}
