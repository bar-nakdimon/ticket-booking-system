package com.barnakdimon.ticketbooking.events;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface TicketRepository extends JpaRepository<Ticket, Long> {

	/** Taking the seats from the event's own venue guarantees that they match. */
	@Modifying
	@Query(nativeQuery = true, value = """
			INSERT INTO tickets (event_id, seat_id, price)
			SELECT e.id, s.id, :price
			FROM events e JOIN seats s ON s.venue_id = e.venue_id
			WHERE e.id = :eventId
			ORDER BY s.id
			""")
	int createForEvent(long eventId, BigDecimal price);

	@Query("""
			select new com.barnakdimon.ticketbooking.events.TicketResponse(
				t.id, s.section, s.rowLabel, s.seatNumber, t.price, t.status)
			from Ticket t join t.seat s
			where t.event.id = :eventId
			order by t.id
			""")
	List<TicketResponse> findByEvent(long eventId);

	/** Returns one event id per ticket that exists. */
	@Query("select t.event.id from Ticket t where t.id in :ids")
	List<Long> findEventIds(Collection<Long> ids);

	@Query("select count(t) from Ticket t where t.id in :ids and t.event.id = :eventId")
	long countInEvent(Collection<Long> ids, long eventId);

	@Query("select sum(t.price) from Ticket t where t.id in :ids")
	BigDecimal sumPrices(Collection<Long> ids);

	/**
	 * Checks and changes the status in one statement. If two transactions compete for the same
	 * ticket, the second waits for the first, sees the new status and updates 0 rows.
	 * @return 1 if the ticket was changed, 0 if it was not in the expected status
	 */
	@Modifying
	@Query("update Ticket t set t.status = :to where t.id = :id and t.status = :from")
	int changeStatus(long id, TicketStatus from, TicketStatus to);

}
