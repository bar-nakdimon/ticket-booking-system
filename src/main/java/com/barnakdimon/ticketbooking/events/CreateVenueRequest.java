package com.barnakdimon.ticketbooking.events;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

record CreateVenueRequest(@NotBlank @Size(max = 200) String name, @NotBlank @Size(max = 100) String city,
		@NotEmpty @Size(max = 20) List<@NotNull @Valid Section> sections) {

	record Section(@NotBlank @Size(max = 50) String name, @Positive @Max(50) int rows,
			@Positive @Max(50) int seatsPerRow) {
	}

}
