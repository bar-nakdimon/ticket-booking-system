package com.barnakdimon.ticketbooking.booking;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import com.barnakdimon.ticketbooking.common.ConflictException;
import com.barnakdimon.ticketbooking.common.InvalidRequestException;
import com.barnakdimon.ticketbooking.common.NotFoundException;
import com.barnakdimon.ticketbooking.events.TicketService;
import com.barnakdimon.ticketbooking.users.UserService;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

/**
 * A booking and its tickets always change in one transaction. Methods that also use {@link HoldGate}
 * start the transaction in code instead of with an annotation, because Redis must be asked before
 * the transaction starts and cleaned up only after it ends.
 */
@Service
@EnableConfigurationProperties(BookingProperties.class)
class BookingService {

	private final BookingRepository bookings;

	private final TicketService ticketService;

	private final UserService userService;

	private final HoldGate gate;

	private final TransactionOperations transaction;

	private final BookingProperties properties;

	private final Clock clock;

	BookingService(BookingRepository bookings, TicketService ticketService, UserService userService,
			HoldGate gate, TransactionOperations transaction, BookingProperties properties, Clock clock) {
		this.bookings = bookings;
		this.ticketService = ticketService;
		this.userService = userService;
		this.gate = gate;
		this.transaction = transaction;
		this.properties = properties;
		this.clock = clock;
	}

	public BookingResponse hold(long userId, List<Long> ticketIds) {
		if (ticketIds.size() > properties.maxTickets()) {
			throw new InvalidRequestException("A booking can include up to " + properties.maxTickets() + " tickets");
		}
		if (new HashSet<>(ticketIds).size() != ticketIds.size()) {
			throw new InvalidRequestException("The same ticket was requested more than once");
		}

		UUID token = UUID.randomUUID();
		if (!gate.tryEnter(ticketIds, token)) {
			throw new ConflictException("One or more tickets are not available");
		}
		try {
			return transaction.execute(status -> {
				// Parallel requests of one user wait here. Otherwise each could miss the others' tickets.
				userService.lock(userId);
				long eventId = ticketService.hold(ticketIds);
				requireWithinLimit(userId, eventId, ticketIds.size());
				Instant expiresAt = clock.instant().plus(properties.holdDuration());
				return BookingResponse.from(bookings.save(new Booking(userId, expiresAt, ticketIds, token)));
			});
		}
		catch (RuntimeException ex) {
			gate.leave(ticketIds, token);
			throw ex;
		}
	}

	/** If this throws, the transaction rolls back and the tickets are free again. */
	private void requireWithinLimit(long userId, long eventId, int requested) {
		List<Long> active = bookings.findActiveTicketIds(userId, clock.instant());
		if (ticketService.countInEvent(active, eventId) + requested > properties.maxTickets()) {
			throw new ConflictException("You can have up to " + properties.maxTickets() + " tickets for one event");
		}
	}

	/** The latest 50, newest first. */
	@Transactional(readOnly = true)
	public List<BookingResponse> findLatest(long userId) {
		return bookings.findTop50ByUserIdOrderByIdDesc(userId).stream().map(BookingResponse::from).toList();
	}

	@Transactional(readOnly = true)
	public BookingResponse find(long userId, long bookingId) {
		return BookingResponse.from(findOwned(userId, bookingId));
	}

	public BookingResponse cancel(long userId, long bookingId) {
		Booking cancelled = transaction.execute(status -> {
			Booking booking = findOwned(userId, bookingId);
			if (bookings.markCancelled(bookingId) == 0) {
				throw new ConflictException("Booking " + bookingId + " is no longer on hold");
			}
			ticketService.release(booking.getTicketIds());
			return booking;
		});
		leaveGate(cancelled);
		return BookingResponse.withStatus(cancelled, BookingStatus.CANCELLED);
	}

	@Transactional(readOnly = true)
	public List<Long> findExpiredHoldIds() {
		return bookings.findExpiredHoldIds(clock.instant());
	}

	/** Does nothing if the booking was paid or cancelled in the meantime. */
	public void expire(long bookingId) {
		Booking expired = transaction.execute(status -> {
			if (bookings.markExpired(bookingId, clock.instant()) == 0) {
				return null;
			}
			Booking booking = bookings.findById(bookingId).orElseThrow();
			ticketService.release(booking.getTicketIds());
			return booking;
		});
		if (expired != null) {
			leaveGate(expired);
		}
	}

	private void leaveGate(Booking booking) {
		if (booking.getHoldToken() != null) {
			gate.leave(booking.getTicketIds(), booking.getHoldToken());
		}
	}

	/** Someone else's booking looks the same as a missing one, so its existence is not revealed. */
	private Booking findOwned(long userId, long bookingId) {
		return bookings.findByIdAndUserId(bookingId, userId)
			.orElseThrow(() -> new NotFoundException("Booking " + bookingId + " not found"));
	}

}
