package com.barnakdimon.ticketbooking.events;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A physical chair. Rows are created in bulk by {@link VenueRepository#createSeats}. */
@Entity
@Table(name = "seats")
class Seat {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String section;

	private String rowLabel;

	private int seatNumber;

	protected Seat() {
	}

}
