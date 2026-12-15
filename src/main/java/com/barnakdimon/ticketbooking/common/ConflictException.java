package com.barnakdimon.ticketbooking.common;

/** The request is valid but the current state does not allow it (HTTP 409). */
public class ConflictException extends RuntimeException {

	public ConflictException(String message) {
		super(message);
	}

}
