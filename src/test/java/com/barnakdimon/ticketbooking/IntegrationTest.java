package com.barnakdimon.ticketbooking;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import com.barnakdimon.ticketbooking.payments.FakePaymentProvider;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/**
 * Starts the whole application with a real PostgreSQL container. All integration tests share one
 * configuration, so Spring starts it only once. Redis may answer more slowly than in real use, so
 * that a busy computer does not fail a test. The expiry job is delayed so tests run it themselves.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = { "booking.expiry-interval=1h", "messaging.outbox-interval=100ms",
		"messaging.retry-delay=50ms", "spring.data.redis.timeout=1s",
		"security.jwt-secret=test-key-that-is-at-least-32-bytes-long" })
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, FakePaymentProvider.class, MovableClock.class })
public @interface IntegrationTest {

}
