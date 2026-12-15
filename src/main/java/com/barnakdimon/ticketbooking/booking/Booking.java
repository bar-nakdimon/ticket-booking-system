package com.barnakdimon.ticketbooking.booking;

import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import org.hibernate.annotations.BatchSize;

/**
 * Refers to the user and tickets by id, because they belong to other modules. The status changes
 * only through {@link BookingRepository}, which checks the current status in the same statement.
 */
@Entity
@Table(name = "bookings")
class Booking {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long userId;

	@Enumerated(EnumType.STRING)
	private BookingStatus status;

	private Instant expiresAt;

	/** Proves ownership of this booking's entries in {@link HoldGate}. Null for old bookings. */
	private UUID holdToken;

	@ElementCollection
	@BatchSize(size = 50) // a list of bookings loads its tickets in one query, not one per booking
	@CollectionTable(name = "booking_tickets", joinColumns = @JoinColumn(name = "booking_id"))
	@Column(name = "ticket_id")
	private Set<Long> ticketIds = new HashSet<>();

	protected Booking() {
	}

	Booking(Long userId, Instant expiresAt, Collection<Long> ticketIds, UUID holdToken) {
		this.userId = userId;
		this.status = BookingStatus.HOLD;
		this.expiresAt = expiresAt;
		this.ticketIds.addAll(ticketIds);
		this.holdToken = holdToken;
	}

	Long getId() {
		return id;
	}

	Long getUserId() {
		return userId;
	}

	BookingStatus getStatus() {
		return status;
	}

	Instant getExpiresAt() {
		return expiresAt;
	}

	UUID getHoldToken() {
		return holdToken;
	}

	List<Long> getTicketIds() {
		return ticketIds.stream().sorted().toList();
	}

}
