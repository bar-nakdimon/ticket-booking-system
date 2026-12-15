package com.barnakdimon.ticketbooking.payments;

/** Message: a payment was saved and should now be charged. */
record PaymentRequested(long paymentId) {
}
