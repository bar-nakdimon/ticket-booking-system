package com.barnakdimon.ticketbooking.messaging;

import java.time.Duration;

import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;

import tools.jackson.core.JacksonException;

/** What happens when a consumer throws: three more attempts, then the dead letter queue. */
@Configuration(proxyBeanMethods = false)
class KafkaErrorConfig {

	private static final int RETRIES = 3;

	@Bean
	DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafka,
			@Value("${messaging.retry-delay}") Duration firstDelay) {
		var deadLetters = new DeadLetterPublishingRecoverer(kafka,
				(message, ex) -> new TopicPartition(Topics.deadLetters(message.topic()), -1));
		var delays = new ExponentialBackOffWithMaxRetries(RETRIES);
		delays.setInitialInterval(firstDelay.toMillis());
		delays.setMultiplier(2);

		var handler = new DefaultErrorHandler(deadLetters, delays);
		handler.addNotRetryableExceptions(JacksonException.class); // an unreadable message never becomes readable
		return handler;
	}

}
