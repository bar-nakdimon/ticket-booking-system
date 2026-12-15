package com.barnakdimon.ticketbooking.payments;

import com.barnakdimon.ticketbooking.security.CurrentUserId;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PaymentController {

	private final PaymentService paymentService;

	PaymentController(PaymentService paymentService) {
		this.paymentService = paymentService;
	}

	/** Accepted, not finished: send the same request again, or read the booking, to see the result. */
	@PostMapping("/api/bookings/{bookingId}/pay")
	@ResponseStatus(HttpStatus.ACCEPTED)
	PaymentResponse pay(@CurrentUserId Long userId,
			@RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
			@PathVariable long bookingId) {
		return paymentService.request(userId, bookingId, idempotencyKey);
	}

}
