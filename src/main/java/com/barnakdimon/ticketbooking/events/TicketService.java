package com.barnakdimon.ticketbooking.events;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;

import com.barnakdimon.ticketbooking.common.ConflictException;
import com.barnakdimon.ticketbooking.common.InvalidRequestException;
import com.barnakdimon.ticketbooking.common.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only place that changes ticket status. MANDATORY means that the caller must already have a
 * transaction, so a ticket and its booking always change together or not at all.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class TicketService {

	private final TicketRepository tickets;

	private final EventRepository events;

	private final Clock clock;

	TicketService(TicketRepository tickets, EventRepository events, Clock clock) {
		this.tickets = tickets;
		this.events = events;
		this.clock = clock;
	}

	/**
	 * Holds all the given tickets, or throws so that the transaction rolls back and none is held.
	 * @return the event of the tickets
	 */
	public long hold(Collection<Long> ticketIds) {
		List<Long> eventIds = tickets.findEventIds(ticketIds);
		if (eventIds.size() != ticketIds.size()) {
			throw new NotFoundException("One or more tickets were not found");
		}
		if (new HashSet<>(eventIds).size() > 1) {
			throw new InvalidRequestException("All tickets in a booking must be for the same event");
		}
		long eventId = eventIds.getFirst();
		if (!events.existsByIdAndStartsAtAfter(eventId, clock.instant())) {
			throw new ConflictException("The event has already started");
		}
		for (long id : inLockOrder(ticketIds)) {
			if (tickets.changeStatus(id, TicketStatus.AVAILABLE, TicketStatus.HELD) == 0) {
				throw new ConflictException("Ticket " + id + " is not available");
			}
		}
		return eventId;
	}

	/** How many of the given tickets belong to the event. */
	public long countInEvent(Collection<Long> ticketIds, long eventId) {
		return tickets.countInEvent(ticketIds, eventId);
	}

	public BigDecimal totalPrice(Collection<Long> ticketIds) {
		return tickets.sumPrices(ticketIds);
	}

	public void sell(Collection<Long> ticketIds) {
		changeHeld(ticketIds, TicketStatus.SOLD);
	}

	public void release(Collection<Long> ticketIds) {
		changeHeld(ticketIds, TicketStatus.AVAILABLE);
	}

	private void changeHeld(Collection<Long> ticketIds, TicketStatus to) {
		for (long id : inLockOrder(ticketIds)) {
			if (tickets.changeStatus(id, TicketStatus.HELD, to) == 0) {
				throw new IllegalStateException("Ticket " + id + " should be HELD by its booking");
			}
		}
	}

	/** Locking rows in the same order everywhere prevents two bookings from waiting for each other. */
	private static List<Long> inLockOrder(Collection<Long> ticketIds) {
		return ticketIds.stream().sorted().toList();
	}

}
