package com.barnakdimon.ticketbooking.payments;

import java.util.Optional;

import com.barnakdimon.ticketbooking.booking.BookingPayments;
import com.barnakdimon.ticketbooking.common.ConflictException;
import com.barnakdimon.ticketbooking.messaging.Outbox;
import com.barnakdimon.ticketbooking.messaging.Topics;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/** Accepts payment requests. {@link PaymentProcessor} charges them later. */
@Service
class PaymentService {

	private final PaymentRepository payments;

	private final BookingPayments bookingPayments;

	private final Outbox outbox;

	private final TransactionOperations transaction;

	PaymentService(PaymentRepository payments, BookingPayments bookingPayments, Outbox outbox,
			TransactionOperations transaction) {
		this.payments = payments;
		this.bookingPayments = bookingPayments;
		this.outbox = outbox;
		this.transaction = transaction;
	}

	/** Repeating a request with the same key returns the same payment, with its current status. */
	PaymentResponse request(long userId, long bookingId, String idempotencyKey) {
		bookingPayments.requireOwner(userId, bookingId);
		return findExisting(bookingId, idempotencyKey).orElseGet(() -> create(bookingId, idempotencyKey));
	}

	private PaymentResponse create(long bookingId, String idempotencyKey) {
		try {
			return transaction.execute(status -> {
				Payment payment = payments
					.save(new Payment(bookingId, idempotencyKey, bookingPayments.amountToPay(bookingId)));
				outbox.add(Topics.PAYMENT_REQUESTED, bookingId, new PaymentRequested(payment.getId()));
				return PaymentResponse.from(payment);
			});
		}
		catch (DataIntegrityViolationException ex) {
			// A unique index refused it: an identical request was faster, or another payment is active.
			return findExisting(bookingId, idempotencyKey).orElseThrow(
					() -> new ConflictException("Booking " + bookingId + " already has an active payment"));
		}
	}

	private Optional<PaymentResponse> findExisting(long bookingId, String idempotencyKey) {
		Optional<Payment> existing = payments.findByIdempotencyKey(idempotencyKey);
		if (existing.isPresent() && existing.get().getBookingId() != bookingId) {
			throw new ConflictException("This Idempotency-Key was already used for another booking");
		}
		return existing.map(PaymentResponse::from);
	}

}
