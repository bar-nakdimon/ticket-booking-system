package com.barnakdimon.ticketbooking.payments;

import com.barnakdimon.ticketbooking.booking.BookingPayments;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Charges a payment. Kafka can deliver a message again, and the application can stop after any line,
 * so running this twice must give the same result as running it once.
 */
@Service
class PaymentProcessor {

	private static final Logger log = LoggerFactory.getLogger(PaymentProcessor.class);

	private final PaymentRepository payments;

	private final BookingPayments bookingPayments;

	private final PaymentProvider provider;

	private final TransactionOperations transaction;

	PaymentProcessor(PaymentRepository payments, BookingPayments bookingPayments, PaymentProvider provider,
			TransactionOperations transaction) {
		this.payments = payments;
		this.bookingPayments = bookingPayments;
		this.provider = provider;
		this.transaction = transaction;
	}

	void process(long paymentId) {
		Payment payment = payments.findById(paymentId).orElseThrow();
		if (payment.getStatus() != PaymentStatus.PENDING) {
			return; // a duplicate message
		}
		if (!bookingPayments.canBePaid(payment.getBookingId())) {
			finishWithoutCharge(paymentId);
			return;
		}
		try {
			// Outside a transaction: a slow provider must not hold a database connection.
			provider.charge(payment.getIdempotencyKey(), payment.getAmount());
		}
		catch (PaymentDeclinedException ex) {
			finishWithoutCharge(paymentId);
			return;
		}
		if (!confirm(paymentId)) {
			finishWithoutCharge(paymentId); // the booking expired or was cancelled during the charge
		}
	}

	/** Payment, booking and tickets change together. */
	private boolean confirm(long paymentId) {
		return transaction.execute(status -> {
			Payment payment = payments.lockById(paymentId).orElseThrow();
			if (payment.getStatus() != PaymentStatus.PENDING) {
				return true; // already finished by a duplicate message
			}
			if (!bookingPayments.confirm(payment.getBookingId())) {
				return false;
			}
			payment.finish(PaymentStatus.SUCCEEDED);
			return true;
		});
	}

	/**
	 * Ends a payment that will not succeed. An earlier attempt may have charged the customer and then
	 * crashed, so the provider is always asked. The lock is held meanwhile, so that a duplicate
	 * message cannot confirm the same payment while it is being refunded.
	 */
	void finishWithoutCharge(long paymentId) {
		transaction.executeWithoutResult(status -> {
			Payment payment = payments.lockById(paymentId).orElseThrow();
			if (payment.getStatus() != PaymentStatus.PENDING) {
				return;
			}
			boolean refunded = provider.refundIfCharged(payment.getIdempotencyKey());
			payment.finish(refunded ? PaymentStatus.REFUNDED : PaymentStatus.FAILED);
			log.info("Payment {} ended as {}", paymentId, payment.getStatus());
		});
	}

}
