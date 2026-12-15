package com.barnakdimon.ticketbooking.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

record LoginRequest(@NotBlank @Size(max = 255) String email, @NotNull @Size(max = 72) String password) {

	/** The generated version would print the password. */
	@Override
	public String toString() {
		return "LoginRequest[email=" + email + "]";
	}

}
