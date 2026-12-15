package com.barnakdimon.ticketbooking.events;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface EventRepository extends JpaRepository<Event, Long> {

	/** Loads the venues in the same query, so listing events does not run one query per venue. */
	@Query("select e from Event e join fetch e.venue order by e.startsAt, e.id")
	List<Event> findAllWithVenue();

	boolean existsByIdAndStartsAtAfter(long id, Instant time);

}
