package com.barnakdimon.ticketbooking.demo;

import java.util.List;

import com.barnakdimon.ticketbooking.events.DemoEvents;
import com.barnakdimon.ticketbooking.users.Role;
import com.barnakdimon.ticketbooking.users.UserService;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Creates what the demo page needs at startup, unless it already exists. */
@Component
@Profile("dev")
class DemoSetup implements ApplicationRunner {

	/** The password is public on purpose, so these users must never exist outside the dev profile. */
	record DemoUser(String name, String email, String password) {
	}

	static final List<DemoUser> USERS = List.of(new DemoUser("Alice", "alice.demo@example.com", "demo-password"),
			new DemoUser("Bob", "bob.demo@example.com", "demo-password"));

	private final UserService userService;

	private final DemoEvents demoEvents;

	DemoSetup(UserService userService, DemoEvents demoEvents) {
		this.userService = userService;
		this.demoEvents = demoEvents;
	}

	@Override
	public void run(ApplicationArguments args) {
		for (DemoUser user : USERS) {
			if (userService.findByEmail(user.email()).isEmpty()) {
				userService.create(user.email(), user.password(), Role.USER);
			}
		}
		if (demoEvents.findCurrent().isEmpty()) {
			demoEvents.create();
		}
	}

}
