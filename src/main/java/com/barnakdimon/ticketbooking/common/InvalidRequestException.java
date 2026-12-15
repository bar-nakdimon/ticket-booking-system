package com.barnakdimon.ticketbooking.common;

/** The request breaks a business rule (HTTP 400). */
public class InvalidRequestException extends RuntimeException {

	public InvalidRequestException(String message) {
		super(message);
	}

}
