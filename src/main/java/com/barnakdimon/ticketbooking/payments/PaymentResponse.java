package com.barnakdimon.ticketbooking.payments;

import java.math.BigDecimal;

record PaymentResponse(long id, long bookingId, BigDecimal amount, PaymentStatus status) {

	static PaymentResponse from(Payment payment) {
		return new PaymentResponse(payment.getId(), payment.getBookingId(), payment.getAmount(), payment.getStatus());
	}

}
