package com.barnakdimon.ticketbooking.security;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** There is no role here on purpose: registration always creates a regular user. */
record RegisterRequest(@NotBlank @Email @Size(max = 255) String email,
		@NotNull @Size(min = 8, max = 72) String password) {

	/** The generated version would print the password. */
	@Override
	public String toString() {
		return "RegisterRequest[email=" + email + "]";
	}

}
