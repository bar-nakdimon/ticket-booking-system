package com.barnakdimon.ticketbooking.security;

import com.barnakdimon.ticketbooking.users.Role;
import com.barnakdimon.ticketbooking.users.UserService;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@SecurityRequirements // no token needed
class AuthController {

	record RegisterResponse(long id) {
	}

	record LoginResponse(String token) {
	}

	private final UserService userService;

	private final AuthService authService;

	AuthController(UserService userService, AuthService authService) {
		this.userService = userService;
		this.authService = authService;
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	RegisterResponse register(@Valid @RequestBody RegisterRequest request) {
		return new RegisterResponse(userService.create(request.email(), request.password(), Role.USER).id());
	}

	@PostMapping("/login")
	LoginResponse login(@Valid @RequestBody LoginRequest request) {
		return new LoginResponse(authService.login(request.email(), request.password()));
	}

}
