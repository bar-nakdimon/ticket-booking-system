package com.barnakdimon.ticketbooking.payments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import com.barnakdimon.ticketbooking.ApiTestSupport;
import com.barnakdimon.ticketbooking.Concurrently;
import com.barnakdimon.ticketbooking.Concurrently.Outcome;
import com.barnakdimon.ticketbooking.common.ConflictException;
import com.barnakdimon.ticketbooking.common.NotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.testcontainers.kafka.KafkaContainer;

/** The whole payment flow with real PostgreSQL and Kafka. Only the payment provider is fake. */
@ExtendWith(OutputCaptureExtension.class)
class PaymentTests extends ApiTestSupport {

	@Autowired
	private PaymentService paymentService;

	@Autowired
	private PaymentProcessor processor;

	@Autowired
	private FakePaymentProvider provider;

	@Autowired
	private KafkaTemplate<String, String> kafka;

	@Autowired
	private KafkaContainer kafkaContainer;

	private long user;

	private long booking;

	@BeforeEach
	void holdOneTicket() {
		provider.reset();
		user = createUser("user@example.com");
		booking = hold(ticketIds(createEvent(createVenue(1))).getFirst());
	}

	@AfterEach
	void resetProvider() {
		provider.reset();
	}

	@Test
	void chargesOnceAndNotifiesTheUser(CapturedOutput output) {
		var payment = paymentService.request(user, booking, "key");

		assertThat(payment.status()).isEqualTo(PaymentStatus.PENDING);
		assertThat(payment.amount()).isEqualByComparingTo("99.90");
		awaitStatus(payment, PaymentStatus.SUCCEEDED);
		assertBookingAndTicket("PAID", "SOLD");
		assertThat(provider.attempts).containsExactly("key");
		await().untilAsserted(
				() -> assertThat(output).contains("Booking " + booking + " confirmed, notifying user " + user));
	}

	@Test
	void sameKeyReturnsTheSamePayment() {
		var first = paymentService.request(user, booking, "key");
		awaitStatus(first, PaymentStatus.SUCCEEDED);

		var repeated = paymentService.request(user, booking, "key");

		assertThat(repeated.id()).isEqualTo(first.id());
		assertThat(repeated.status()).isEqualTo(PaymentStatus.SUCCEEDED);
		assertThat(provider.attempts).hasSize(1);
	}

	@Test
	void parallelRequestsWithTheSameKeyCreateOnePayment() throws Exception {
		Callable<PaymentResponse> request = () -> paymentService.request(user, booking, "key");

		var outcomes = Concurrently.run(Collections.nCopies(10, request));

		assertThat(outcomes).allMatch(Outcome::succeeded);
		assertThat(outcomes).extracting(outcome -> outcome.value().id()).containsOnly(outcomes.getFirst().value().id());
		awaitStatus(outcomes.getFirst().value(), PaymentStatus.SUCCEEDED);
		assertThat(provider.charged).containsExactly("key");
	}

	@Test
	void parallelRequestsWithDifferentKeysChargeOnce() throws Exception {
		List<Callable<PaymentResponse>> requests = new ArrayList<>();
		for (int i = 0; i < 10; i++) {
			String key = "key-" + i;
			requests.add(() -> paymentService.request(user, booking, key));
		}

		var outcomes = Concurrently.run(requests);

		assertThat(outcomes).filteredOn(Outcome::succeeded).hasSize(1);
		assertThat(outcomes).filteredOn(outcome -> !outcome.succeeded())
			.extracting(Outcome::error)
			.hasOnlyElementsOfType(ConflictException.class);
		awaitBooking("PAID");
		assertThat(provider.charged).hasSize(1);
	}

	@Test
	void duplicateMessagesAreIgnored() throws Exception {
		var payment = paymentService.request(user, booking, "key");
		awaitStatus(payment, PaymentStatus.SUCCEEDED);

		// Sent again by Kafka, and processed by several threads at once.
		kafka.send("payment-requested", Long.toString(booking), "{\"paymentId\": %d}".formatted(payment.id())).get();
		Callable<Void> process = () -> {
			processor.process(payment.id());
			return null;
		};
		assertThat(Concurrently.run(Collections.nCopies(5, process))).allMatch(Outcome::succeeded);

		assertThat(provider.attempts).hasSize(1);
		assertThat(status(payment)).isEqualTo("SUCCEEDED");
		assertBookingAndTicket("PAID", "SOLD");
	}

	@Test
	void retriesWhenTheProviderIsTemporarilyUnavailable() {
		var failures = new AtomicInteger(2);
		provider.beforeCharge = () -> {
			if (failures.getAndDecrement() > 0) {
				throw new IllegalStateException("unavailable");
			}
		};

		awaitStatus(paymentService.request(user, booking, "key"), PaymentStatus.SUCCEEDED);

		assertThat(provider.attempts).hasSize(3);
		assertBookingAndTicket("PAID", "SOLD");
	}

	@Test
	void failsAfterAllAttemptsAndAllowsANewPayment() {
		provider.beforeCharge = () -> {
			throw new IllegalStateException("unavailable");
		};

		awaitStatus(paymentService.request(user, booking, "key"), PaymentStatus.FAILED);

		assertThat(provider.attempts).hasSize(4); // the first attempt and three retries
		assertBookingAndTicket("HOLD", "HELD");

		provider.reset();
		awaitStatus(paymentService.request(user, booking, "another-key"), PaymentStatus.SUCCEEDED);
	}

	@Test
	void declinedCardIsNotRetried() {
		provider.beforeCharge = () -> {
			throw new PaymentDeclinedException();
		};

		awaitStatus(paymentService.request(user, booking, "key"), PaymentStatus.FAILED);

		assertThat(provider.attempts).hasSize(1);
		assertBookingAndTicket("HOLD", "HELD");
	}

	@Test
	void refundsWhenTheBookingIsCancelledDuringTheCharge() {
		provider.afterCharge = this::cancelBooking;

		awaitStatus(paymentService.request(user, booking, "key"), PaymentStatus.REFUNDED);

		assertThat(provider.charged).isEmpty();
		assertBookingAndTicket("CANCELLED", "AVAILABLE");
	}

	/** After the crash the booking can no longer be paid, but the customer was already charged. */
	@Test
	void refundsAChargeFromAnAttemptThatCrashed() {
		provider.afterCharge = () -> {
			cancelBooking();
			throw new IllegalStateException("crashed after charging");
		};

		awaitStatus(paymentService.request(user, booking, "key"), PaymentStatus.REFUNDED);

		assertThat(provider.attempts).hasSize(1);
		assertThat(provider.charged).isEmpty();
	}

	/** A duplicate message ends the payment while the first charge is still on its way. */
	@Test
	void lateChargeIsRefusedAfterThePaymentEnded() throws Exception {
		var charging = new CountDownLatch(1);
		var paymentEnded = new CountDownLatch(1);
		provider.beforeCharge = () -> {
			charging.countDown();
			awaitLatch(paymentEnded);
		};
		var payment = paymentService.request(user, booking, "key");
		awaitLatch(charging);

		cancelBooking();
		processor.process(payment.id());
		paymentEnded.countDown();

		assertThat(status(payment)).isEqualTo("FAILED");
		await().during(Duration.ofMillis(500)).untilAsserted(() -> assertThat(provider.charged).isEmpty());
	}

	@Test
	void expiredBookingIsNotCharged() {
		provider.beforeCharge = () -> {
			throw new AssertionError("must not be charged");
		};
		var payment = pauseKafkaWhile(() -> {
			var requested = paymentService.request(user, booking, "key");
			jdbc.sql("UPDATE bookings SET expires_at = now() - interval '1 hour'").update();
			return requested;
		});

		awaitStatus(payment, PaymentStatus.FAILED);

		assertThat(provider.attempts).isEmpty();
	}

	@Test
	void messageWaitsInTheOutboxWhileKafkaIsUnavailable() {
		var payment = pauseKafkaWhile(() -> {
			var requested = paymentService.request(user, booking, "key");
			// Longer than the producer's timeout, so at least one attempt to send has failed.
			await().during(Duration.ofSeconds(6)).atMost(Duration.ofSeconds(10)).until(() -> unsentMessages() == 1);
			return requested;
		});

		awaitStatus(payment, PaymentStatus.SUCCEEDED);
		assertBookingAndTicket("PAID", "SOLD");
		assertThat(provider.charged).containsExactly("key");
	}

	@Test
	void refusedRequestLeavesNoPaymentAndNoMessage() {
		cancelBooking();

		assertThatThrownBy(() -> paymentService.request(user, booking, "key")).isInstanceOf(ConflictException.class);

		assertThat(count("payments")).isZero();
		assertThat(count("outbox")).isZero();
	}

	@Test
	void keyCannotBeReusedForAnotherBookingOrUser() {
		awaitStatus(paymentService.request(user, booking, "key"), PaymentStatus.SUCCEEDED);
		long otherBooking = hold(ticketIds(createEvent(createVenue(1))).getFirst());
		long otherUser = createUser("other@example.com");

		assertThatThrownBy(() -> paymentService.request(user, otherBooking, "key"))
			.isInstanceOf(ConflictException.class);
		assertThatThrownBy(() -> paymentService.request(otherUser, booking, "key"))
			.isInstanceOf(NotFoundException.class);
	}

	@Test
	void requiresAnIdempotencyKey() {
		assertThat(mvc.post().uri("/api/bookings/{id}/pay", booking).header("Authorization", userToken(user)))
			.hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(mvc.post()
			.uri("/api/bookings/{id}/pay", booking)
			.header("Authorization", userToken(user))
			.header("Idempotency-Key", " ")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	/** Nobody knows whether the customer was charged, so the payment must not claim a result. */
	@Test
	void paymentStaysPendingWhenTheProviderCannotConfirmTheResult(CapturedOutput output) {
		provider.beforeCharge = () -> {
			throw new IllegalStateException("unavailable");
		};
		provider.refundsUnavailable = true;

		var payment = paymentService.request(user, booking, "key");

		await().untilAsserted(() -> assertThat(output).contains("Payment needs a manual check"));
		assertThat(status(payment)).isEqualTo("PENDING");
	}

	@Test
	void unreadableMessageDoesNotBlockTheNextOne(CapturedOutput output) throws Exception {
		kafka.send("payment-requested", Long.toString(booking), "not json").get();

		awaitStatus(paymentService.request(user, booking, "key"), PaymentStatus.SUCCEEDED);
		await().untilAsserted(() -> assertThat(output).contains("Payment needs a manual check, message: not json"));
	}

	private long hold(long ticketId) {
		return id(mvc.post()
			.uri("/api/bookings")
			.header("Authorization", userToken(user))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"ticketIds\": [%d]}".formatted(ticketId))
			.exchange());
	}

	private void cancelBooking() {
		assertThat(mvc.post().uri("/api/bookings/{id}/cancel", booking).header("Authorization", userToken(user))).hasStatusOk();
	}

	private <T> T pauseKafkaWhile(Supplier<T> action) {
		var docker = kafkaContainer.getDockerClient();
		docker.pauseContainerCmd(kafkaContainer.getContainerId()).exec();
		try {
			return action.get();
		}
		finally {
			docker.unpauseContainerCmd(kafkaContainer.getContainerId()).exec();
		}
	}

	private static void awaitLatch(CountDownLatch latch) {
		try {
			assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
		}
		catch (InterruptedException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private void awaitStatus(PaymentResponse payment, PaymentStatus expected) {
		await().atMost(Duration.ofSeconds(30))
			.untilAsserted(() -> assertThat(status(payment)).isEqualTo(expected.name()));
	}

	private void awaitBooking(String expected) {
		await().untilAsserted(
				() -> assertThat(jdbc.sql("SELECT status FROM bookings WHERE id = ?").param(booking).query(String.class).single())
					.isEqualTo(expected));
	}

	private void assertBookingAndTicket(String bookingStatus, String ticketStatus) {
		assertThat(jdbc.sql("""
				SELECT b.status || ' ' || t.status FROM bookings b
				JOIN booking_tickets bt ON bt.booking_id = b.id JOIN tickets t ON t.id = bt.ticket_id
				WHERE b.id = ?""").param(booking).query(String.class).single())
			.isEqualTo(bookingStatus + " " + ticketStatus);
	}

	private String status(PaymentResponse payment) {
		return jdbc.sql("SELECT status FROM payments WHERE id = ?").param(payment.id()).query(String.class).single();
	}

	private long unsentMessages() {
		return jdbc.sql("SELECT count(*) FROM outbox WHERE sent_at IS NULL").query(Long.class).single();
	}

	private long count(String table) {
		return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
	}

}
