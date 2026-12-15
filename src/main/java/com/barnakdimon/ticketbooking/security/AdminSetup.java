package com.barnakdimon.ticketbooking.security;

import com.barnakdimon.ticketbooking.users.Role;
import com.barnakdimon.ticketbooking.users.UserService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** Creates the first administrator, because registration creates only regular users. */
@Component
class AdminSetup implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(AdminSetup.class);

	private final UserService userService;

	private final SecurityProperties properties;

	AdminSetup(UserService userService, SecurityProperties properties) {
		this.userService = userService;
		this.properties = properties;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (!StringUtils.hasText(properties.adminEmail()) || !StringUtils.hasText(properties.adminPassword())) {
			return;
		}
		var existing = userService.findByEmail(properties.adminEmail());
		if (existing.isEmpty()) {
			userService.create(properties.adminEmail(), properties.adminPassword(), Role.ADMIN);
			log.info("Administrator created");
		}
		else if (existing.get().role() != Role.ADMIN) {
			// Never promote it: someone else may have registered this email first.
			log.warn("The administrator email belongs to a regular user, so no administrator was created");
		}
	}

}
