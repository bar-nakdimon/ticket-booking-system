package com.barnakdimon.ticketbooking.booking;

/** Message: the booking was paid and the tickets belong to the user. */
public record BookingConfirmed(long bookingId, long userId) {
}
