package com.barnakdimon.ticketbooking.booking;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

record HoldRequest(@NotEmpty List<@NotNull Long> ticketIds) {
}
