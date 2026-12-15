package com.barnakdimon.ticketbooking.events;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

record CreateEventRequest(@NotNull Long venueId, @NotBlank @Size(max = 200) String name,
		@NotNull @Future Instant startsAt,
		@NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal ticketPrice) {
}
