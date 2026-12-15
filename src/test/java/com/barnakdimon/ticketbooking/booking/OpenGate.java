package com.barnakdimon.ticketbooking.booking;

import java.util.Collection;
import java.util.UUID;

/** Lets every request through to PostgreSQL, as happens when Redis is unavailable. */
class OpenGate extends HoldGate {

	OpenGate() {
		super(null, null);
	}

	@Override
	boolean tryEnter(Collection<Long> ticketIds, UUID token) {
		return true;
	}

	@Override
	void leave(Collection<Long> ticketIds, UUID token) {
	}

}
