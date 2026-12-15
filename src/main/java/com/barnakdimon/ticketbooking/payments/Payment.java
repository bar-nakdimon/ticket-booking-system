package com.barnakdimon.ticketbooking.payments;

import java.math.BigDecimal;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "payments")
class Payment {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long bookingId;

	private String idempotencyKey;

	private BigDecimal amount;

	@Enumerated(EnumType.STRING)
	private PaymentStatus status;

	protected Payment() {
	}

	Payment(Long bookingId, String idempotencyKey, BigDecimal amount) {
		this.bookingId = bookingId;
		this.idempotencyKey = idempotencyKey;
		this.amount = amount;
		this.status = PaymentStatus.PENDING;
	}

	Long getId() {
		return id;
	}

	Long getBookingId() {
		return bookingId;
	}

	String getIdempotencyKey() {
		return idempotencyKey;
	}

	BigDecimal getAmount() {
		return amount;
	}

	PaymentStatus getStatus() {
		return status;
	}

	/** Only for a payment that was loaded with {@link PaymentRepository#lockById}. */
	void finish(PaymentStatus result) {
		this.status = result;
	}

}
