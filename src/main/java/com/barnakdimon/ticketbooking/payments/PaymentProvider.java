package com.barnakdimon.ticketbooking.payments;

import java.math.BigDecimal;

/**
 * The external company that charges cards. As with real providers, both calls are safe to repeat with
 * the same key. Any exception other than {@link PaymentDeclinedException} is treated as temporary.
 */
interface PaymentProvider {

	/** Charges once per key, however many times it is called. */
	void charge(String key, BigDecimal amount) throws PaymentDeclinedException;

	/**
	 * Makes sure that the customer is not charged for this key, now or later: a charge that is still on
	 * its way will be declined.
	 * @return whether there was a charge to give back
	 */
	boolean refundIfCharged(String key);

}
