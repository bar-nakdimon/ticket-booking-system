package com.barnakdimon.ticketbooking.events;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "venues")
class Venue {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String name;

	private String city;

	protected Venue() {
	}

	Venue(String name, String city) {
		this.name = name;
		this.city = city;
	}

	Long getId() {
		return id;
	}

	String getName() {
		return name;
	}

	String getCity() {
		return city;
	}

}
