package com.barnakdimon.ticketbooking.events;

import java.math.BigDecimal;

record TicketResponse(Long id, String section, String row, int seatNumber, BigDecimal price, TicketStatus status) {
}
