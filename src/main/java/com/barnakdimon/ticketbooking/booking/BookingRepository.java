package com.barnakdimon.ticketbooking.booking;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/**
 * Every status change requires the booking to still be in HOLD. If payment, cancellation and expiry
 * compete for one booking, only the first updates a row; the others get 0.
 */
interface BookingRepository extends JpaRepository<Booking, Long> {

	Optional<Booking> findByIdAndUserId(long id, long userId);

	@Query("select b.id from Booking b where b.status = HOLD and b.expiresAt <= :now order by b.expiresAt")
	List<Long> findExpiredHoldIds(Instant now);

	@Modifying
	@Query("update Booking b set b.status = PAID where b.id = :id and b.status = HOLD and b.expiresAt > :now")
	int markPaid(long id, Instant now);

	@Modifying
	@Query("update Booking b set b.status = CANCELLED where b.id = :id and b.status = HOLD")
	int markCancelled(long id);

	@Modifying
	@Query("update Booking b set b.status = EXPIRED where b.id = :id and b.status = HOLD and b.expiresAt <= :now")
	int markExpired(long id, Instant now);

}
