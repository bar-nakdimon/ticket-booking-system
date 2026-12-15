package com.barnakdimon.ticketbooking.security;

import com.barnakdimon.ticketbooking.common.UnauthorizedException;
import com.barnakdimon.ticketbooking.users.UserAccount;
import com.barnakdimon.ticketbooking.users.UserService;

import org.springframework.stereotype.Service;

@Service
class AuthService {

	private final UserService userService;

	private final LoginLimiter limiter;

	private final TokenService tokens;

	AuthService(UserService userService, LoginLimiter limiter, TokenService tokens) {
		this.userService = userService;
		this.limiter = limiter;
		this.tokens = tokens;
	}

	String login(String email, String password) {
		String normalizedEmail = UserService.normalizeEmail(email);
		limiter.countAttempt(normalizedEmail);
		// The same answer for a wrong password and an unknown email.
		UserAccount user = userService.authenticate(normalizedEmail, password)
			.orElseThrow(() -> new UnauthorizedException("Wrong email or password"));
		limiter.reset(normalizedEmail);
		return tokens.create(user.id(), user.role());
	}

}
