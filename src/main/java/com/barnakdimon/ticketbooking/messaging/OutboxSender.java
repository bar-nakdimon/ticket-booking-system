package com.barnakdimon.ticketbooking.messaging;

import java.util.List;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sends saved messages to Kafka. If the application stops after sending but before the commit, the
 * message is sent again, so consumers must accept duplicates ("at least once" delivery).
 */
@Component
class OutboxSender {

	private static final Logger log = LoggerFactory.getLogger(OutboxSender.class);

	private static final int SEND_TIMEOUT_SECONDS = 10;

	private final JdbcClient jdbc;

	private final KafkaTemplate<String, String> kafka;

	OutboxSender(JdbcClient jdbc, KafkaTemplate<String, String> kafka) {
		this.jdbc = jdbc;
		this.kafka = kafka;
	}

	private record Message(long id, String topic, String messageKey, String payload) {
	}

	/** SKIP LOCKED lets several application servers run this without sending the same rows. */
	@Scheduled(initialDelayString = "${messaging.outbox-interval}", fixedDelayString = "${messaging.outbox-interval}")
	@Transactional
	public void sendPending() {
		List<Message> messages = jdbc.sql("""
				SELECT id, topic, message_key, payload FROM outbox
				WHERE sent_at IS NULL ORDER BY id LIMIT 100
				FOR UPDATE SKIP LOCKED
				""").query(Message.class).list();
		for (Message message : messages) {
			try {
				// Wait for Kafka to confirm before marking the message as sent.
				kafka.send(message.topic(), message.messageKey(), message.payload())
					.get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
			}
			catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
				return;
			}
			catch (Exception ex) {
				log.warn("Kafka is unavailable, {} messages stay in the outbox: {}", messages.size(), ex.toString());
				return; // keeps the order, and commits the messages that were already sent
			}
			jdbc.sql("UPDATE outbox SET sent_at = now() WHERE id = ?").param(message.id()).update();
		}
	}

}
