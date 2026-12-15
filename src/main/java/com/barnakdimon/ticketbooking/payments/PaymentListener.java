package com.barnakdimon.ticketbooking.payments;

import com.barnakdimon.ticketbooking.messaging.Topics;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;

/** Reads payment messages from Kafka. Errors are retried as configured in KafkaErrorConfig. */
@Component
class PaymentListener {

	private static final Logger log = LoggerFactory.getLogger(PaymentListener.class);

	private final PaymentProcessor processor;

	private final ObjectMapper json;

	PaymentListener(PaymentProcessor processor, ObjectMapper json) {
		this.processor = processor;
		this.json = json;
	}

	@KafkaListener(topics = Topics.PAYMENT_REQUESTED, groupId = "payments")
	void onPaymentRequested(String message) {
		processor.process(json.readValue(message, PaymentRequested.class).paymentId());
	}

	/**
	 * All attempts failed. If even the provider cannot say whether the customer was charged, the
	 * payment stays PENDING instead of claiming a result that may be false, and a person must check it.
	 */
	@KafkaListener(topics = Topics.PAYMENT_REQUESTED_DEAD_LETTERS, groupId = "payments-dead-letters")
	void onDeadLetter(String message) {
		try {
			processor.finishWithoutCharge(json.readValue(message, PaymentRequested.class).paymentId());
		}
		catch (RuntimeException ex) {
			log.error("Payment needs a manual check, message: {}", message, ex);
		}
	}

}
