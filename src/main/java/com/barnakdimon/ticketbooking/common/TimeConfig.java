package com.barnakdimon.ticketbooking.common;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
class TimeConfig {

	/** Injected instead of calling Instant.now(), so unit tests can fix the time. */
	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

}
