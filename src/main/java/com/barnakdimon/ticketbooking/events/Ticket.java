package com.barnakdimon.ticketbooking.events;

import java.math.BigDecimal;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * One seat at one event. There is no status setter on purpose: the status changes only through
 * {@link TicketRepository#changeStatus}, which checks the current status in the same statement.
 */
@Entity
@Table(name = "tickets")
class Ticket {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "event_id")
	private Event event;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "seat_id")
	private Seat seat;

	private BigDecimal price;

	@Enumerated(EnumType.STRING)
	private TicketStatus status;

	protected Ticket() {
	}

}
