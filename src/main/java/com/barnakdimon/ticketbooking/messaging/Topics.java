package com.barnakdimon.ticketbooking.messaging;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin.NewTopics;

/** All Kafka topics. They are created at startup if they do not exist. */
@Configuration(proxyBeanMethods = false)
public class Topics {

	public static final String PAYMENT_REQUESTED = "payment-requested";

	public static final String PAYMENT_REQUESTED_DEAD_LETTERS = PAYMENT_REQUESTED + "-dlt";

	public static final String BOOKING_CONFIRMED = "booking-confirmed";

	static String deadLetters(String topic) {
		return topic + "-dlt";
	}

	@Bean
	NewTopics topicsToCreate() {
		return new NewTopics(topic(PAYMENT_REQUESTED), topic(PAYMENT_REQUESTED_DEAD_LETTERS), topic(BOOKING_CONFIRMED),
				topic(deadLetters(BOOKING_CONFIRMED)));
	}

	private static NewTopic topic(String name) {
		return TopicBuilder.name(name).partitions(3).replicas(1).build();
	}

}
