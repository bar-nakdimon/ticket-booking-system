package com.barnakdimon.ticketbooking.events;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface VenueRepository extends JpaRepository<Venue, Long> {

	/** Creates a whole section in one statement instead of one INSERT per seat. */
	@Modifying
	@Query(nativeQuery = true, value = """
			INSERT INTO seats (venue_id, section, row_label, seat_number)
			SELECT :venueId, :section, CAST(r AS varchar), n
			FROM generate_series(1, :rows) AS r, generate_series(1, :seatsPerRow) AS n
			ORDER BY r, n
			""")
	int createSeats(long venueId, String section, int rows, int seatsPerRow);

}
