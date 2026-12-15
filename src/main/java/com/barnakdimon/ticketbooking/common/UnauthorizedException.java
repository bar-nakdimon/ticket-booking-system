package com.barnakdimon.ticketbooking.common;

/** The caller did not prove who they are (HTTP 401). */
public class UnauthorizedException extends RuntimeException {

	public UnauthorizedException(String message) {
		super(message);
	}

}
