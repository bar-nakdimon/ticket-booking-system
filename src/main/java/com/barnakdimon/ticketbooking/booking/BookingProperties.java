package com.barnakdimon.ticketbooking.booking;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("booking")
record BookingProperties(Duration holdDuration, int maxTickets) {
}
