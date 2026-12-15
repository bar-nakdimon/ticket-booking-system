package com.barnakdimon.ticketbooking.events;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "events")
class Event {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "venue_id")
	private Venue venue;

	private String name;

	private Instant startsAt;

	protected Event() {
	}

	Event(Venue venue, String name, Instant startsAt) {
		this.venue = venue;
		this.name = name;
		this.startsAt = startsAt;
	}

	Long getId() {
		return id;
	}

	Venue getVenue() {
		return venue;
	}

	String getName() {
		return name;
	}

	Instant getStartsAt() {
		return startsAt;
	}

}
