package com.barnakdimon.ticketbooking.common;

/** The caller must wait before trying again (HTTP 429). */
public class TooManyRequestsException extends RuntimeException {

	public TooManyRequestsException(String message) {
		super(message);
	}

}
