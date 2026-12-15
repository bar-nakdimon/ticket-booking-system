package com.barnakdimon.ticketbooking.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("security")
record SecurityProperties(String jwtSecret, Duration tokenLifetime, int maxLoginAttempts, Duration loginLockDuration,
		String adminEmail, String adminPassword) {

	private static final int MIN_SECRET_BYTES = 32;

	SecurityProperties {
		if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
			throw new IllegalArgumentException("JWT_SECRET must have at least " + MIN_SECRET_BYTES + " bytes");
		}
	}

}
