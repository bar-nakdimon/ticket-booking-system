package com.barnakdimon.ticketbooking.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import com.barnakdimon.ticketbooking.ApiTestSupport;
import com.barnakdimon.ticketbooking.Concurrently;
import com.barnakdimon.ticketbooking.Concurrently.Outcome;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.testcontainers.containers.GenericContainer;

class AuthTests extends ApiTestSupport {

	private static final String EMAIL = "user@example.com";

	private static final String PASSWORD = "correct-password";

	@Autowired
	private JwtDecoder decoder;

	@Autowired
	private GenericContainer<?> redisContainer;

	@Test
	void registeredUserCanLogIn() throws Exception {
		long userId = id(register(EMAIL, PASSWORD));

		var token = decoder.decode(token(login(EMAIL, PASSWORD)));

		assertThat(token.getSubject()).isEqualTo(Long.toString(userId));
		assertThat(token.getClaimAsString("role")).isEqualTo("USER");
		assertThat(token.getClaims()).containsOnlyKeys("sub", "role", "iat", "exp");
	}

	@Test
	void passwordIsStoredOnlyAsAHash() {
		register(EMAIL, PASSWORD);

		assertThat(jdbc.sql("SELECT password_hash FROM users").query(String.class).single()).startsWith("$2")
			.doesNotContain(PASSWORD);
	}

	@Test
	void registrationCannotChooseARole() {
		send("register", """
				{"email": "user@example.com", "password": "correct-password", "role": "ADMIN"}""");

		assertThat(jdbc.sql("SELECT count(*) FROM users").query(Long.class).single()).isEqualTo(1);
		assertThat(jdbc.sql("SELECT count(*) FROM users WHERE role = 'ADMIN'").query(Long.class).single()).isZero();
	}

	@Test
	void rejectsInvalidRegistration() {
		register(EMAIL, PASSWORD);

		assertThat(register("USER@example.com", PASSWORD)).hasStatus(HttpStatus.CONFLICT);
		assertThat(register("not an email", PASSWORD)).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(register("new@example.com", "short")).hasStatus(HttpStatus.BAD_REQUEST);
		// 40 characters, but 80 bytes
		assertThat(register("new@example.com", "א".repeat(40))).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void rejectsLoginWithAnUnreadableEmail() {
		assertThat(login("a\\u0000@example.com", PASSWORD)).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void wrongPasswordAndUnknownEmailLookTheSame() throws Exception {
		register(EMAIL, PASSWORD);

		var wrongPassword = login(EMAIL, "wrong-password");
		var unknownEmail = login("unknown@example.com", PASSWORD);

		assertThat(wrongPassword).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(unknownEmail).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(unknownEmail.getResponse().getContentAsString())
			.isEqualTo(wrongPassword.getResponse().getContentAsString());
	}

	@Test
	void blocksLoginAfterFiveFailures() {
		register(EMAIL, PASSWORD);
		failToLogIn(5);

		// Even the correct password, and even if the email is typed differently.
		assertThat(login(EMAIL, PASSWORD)).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
		assertThat(login("USER@Example.com", PASSWORD)).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
		// Not exact: Redis uses the clock inside Docker, which can be adjusted while the test runs.
		assertThat(redis.getExpire("login:attempts:" + EMAIL)).isBetween(14 * 60L, 15 * 60L + 5);
	}

	@Test
	void successfulLoginResetsTheCount() {
		register(EMAIL, PASSWORD);
		failToLogIn(4);
		assertThat(login(EMAIL, PASSWORD)).hasStatusOk();

		failToLogIn(4);

		assertThat(login(EMAIL, PASSWORD)).hasStatusOk();
	}

	@Test
	void parallelGuessesCannotPassTheLimit() throws Exception {
		register(EMAIL, PASSWORD);
		List<Callable<Integer>> guesses = new ArrayList<>();
		for (int i = 0; i < 30; i++) {
			guesses.add(() -> login(EMAIL, "wrong-password").getResponse().getStatus());
		}

		var outcomes = Concurrently.run(guesses);

		assertThat(outcomes).extracting(Outcome::value).filteredOn(status -> status == 401).hasSize(5);
		assertThat(outcomes).extracting(Outcome::value).filteredOn(status -> status == 429).hasSize(25);
	}

	@Test
	void loginWorksWhileRedisDoesNotAnswer() {
		register(EMAIL, PASSWORD);
		var docker = redisContainer.getDockerClient();
		docker.pauseContainerCmd(redisContainer.getContainerId()).exec();
		try {
			assertThat(login(EMAIL, PASSWORD)).hasStatusOk();
			assertThat(login(EMAIL, "wrong-password")).hasStatus(HttpStatus.UNAUTHORIZED);
		}
		finally {
			docker.unpauseContainerCmd(redisContainer.getContainerId()).exec();
		}
	}

	private void failToLogIn(int times) {
		for (int i = 0; i < times; i++) {
			assertThat(login(EMAIL, "wrong-password")).hasStatus(HttpStatus.UNAUTHORIZED);
		}
	}

	private MvcTestResult register(String email, String password) {
		return send("register", "{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password));
	}

	private MvcTestResult login(String email, String password) {
		return send("login", "{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password));
	}

	private MvcTestResult send(String action, String json) {
		return mvc.post().uri("/api/auth/" + action).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
	}

	private static String token(MvcTestResult login) throws Exception {
		return JsonPath.read(login.getResponse().getContentAsString(), "$.token");
	}

}
