package com.barnakdimon.ticketbooking.messaging;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.ObjectMapper;

/** Saves messages that {@link OutboxSender} later sends to Kafka. */
@Component
public class Outbox {

	private final JdbcClient jdbc;

	private final ObjectMapper json;

	Outbox(JdbcClient jdbc, ObjectMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	/**
	 * MANDATORY: the caller's transaction saves the message together with the change it describes, so
	 * either both exist or neither does.
	 * @param key messages with the same key are read in order
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void add(String topic, long key, Object message) {
		jdbc.sql("INSERT INTO outbox (topic, message_key, payload) VALUES (?, ?, ?)")
			.params(topic, Long.toString(key), json.writeValueAsString(message))
			.update();
	}

}
