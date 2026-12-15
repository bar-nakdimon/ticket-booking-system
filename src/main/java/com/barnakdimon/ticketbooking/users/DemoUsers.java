package com.barnakdimon.ticketbooking.users;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Creates two users to try the API with, until registration is added in stage 6. */
@Component
@Profile("dev")
class DemoUsers implements CommandLineRunner {

	private static final Logger log = LoggerFactory.getLogger(DemoUsers.class);

	private final UserRepository users;

	DemoUsers(UserRepository users) {
		this.users = users;
	}

	@Override
	public void run(String... args) {
		if (users.count() == 0) {
			// "!" is not a valid password hash, so nobody can ever log in as these users.
			users.saveAll(List.of(new User("demo1@example.com", "!", "USER"),
					new User("demo2@example.com", "!", "USER")));
		}
		users.findAll().forEach(user -> log.info("Demo user: X-User-Id {} ({})", user.getId(), user.getEmail()));
	}

}
