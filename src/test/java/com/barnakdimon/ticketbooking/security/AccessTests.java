package com.barnakdimon.ticketbooking.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import com.barnakdimon.ticketbooking.ApiTestSupport;
import com.barnakdimon.ticketbooking.users.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

/** Who may call what, and which tokens are accepted. */
class AccessTests extends ApiTestSupport {

	private static final String SECRET = "test-key-that-is-at-least-32-bytes-long";

	/**
	 * The body is empty, so an allowed request fails later with another status. 400 and 404 mean that
	 * security let the request through.
	 */
	@ParameterizedTest
	@CsvSource({
			// method, path, guest, user, admin
			"GET,  /api/events,              200, 200, 200", //
			"GET,  /api/events/999/tickets,  404, 404, 404", //
			"GET,  /,                        200, 200, 200", //
			"GET,  /css/style.css,           200, 200, 200", //
			"GET,  /api/demo,                404, 404, 404", // only in the dev profile
			"POST, /api/demo/reset,          401, 404, 404", //
			"GET,  /v3/api-docs,             200, 200, 200", //
			"POST, /api/auth/register,       400, 400, 400", //
			"POST, /api/auth/login,          400, 400, 400", //
			"POST, /api/venues,              401, 403, 400", //
			"POST, /api/events,              401, 403, 400", //
			"POST, /api/bookings,            401, 400, 400", //
			"GET,  /api/bookings,            401, 200, 200", //
			"GET,  /api/bookings/999,        401, 404, 404", //
			"POST, /api/bookings/999/pay,    401, 400, 400", //
			"POST, /api/bookings/999/cancel, 401, 404, 404", //
			"GET,  /api/anything-new,        401, 403, 403" })
	void enforcesRoles(String method, String path, int guest, int user, int admin) {
		assertThat(call(method, path, null)).as("guest").isEqualTo(guest);
		assertThat(call(method, path, userToken(1))).as("user").isEqualTo(user);
		assertThat(call(method, path, adminToken())).as("admin").isEqualTo(admin);
	}

	@Test
	void errorsUseTheStandardFormat() {
		assertThat(mvc.get().uri("/api/bookings/1")).hasStatus(HttpStatus.UNAUTHORIZED)
			.hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
			.hasHeader("WWW-Authenticate", "Bearer")
			.bodyJson()
			.extractingPath("$.detail")
			.isEqualTo("A valid token is required");
	}

	@Test
	void rejectsExpiredToken() {
		assertThat(statusWith(token(SECRET, Instant.now().minus(Duration.ofHours(1))))).isEqualTo(401);
	}

	@Test
	void rejectsTokenSignedWithAnotherKey() {
		assertThat(statusWith(token("another-key-that-is-at-least-32-bytes", Instant.now()))).isEqualTo(401);
		assertThat(statusWith(token(SECRET, Instant.now()))).isEqualTo(404); // accepted
	}

	@Test
	void rejectsTokenWithAChangedRole() {
		String[] parts = token(SECRET, Instant.now()).split("\\.");
		String claims = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
		assertThat(claims).contains("\"USER\"");
		String forged = parts[0] + "." + encode(claims.replace("USER", "ADMIN")) + "." + parts[2];

		assertThat(call("POST", "/api/venues", "Bearer " + forged)).isEqualTo(401);
	}

	/** An old attack: claim that the token needs no signature. */
	@Test
	void rejectsUnsignedToken() {
		String claims = token(SECRET, Instant.now()).split("\\.")[1];

		assertThat(statusWith(encode("{\"alg\":\"none\"}") + "." + claims + ".")).isEqualTo(401);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "too-short" })
	void refusesToStartWithAWeakSecret(String secret) {
		assertThatThrownBy(() -> properties(secret)).isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("JWT_SECRET");
	}

	private int statusWith(String token) {
		return call("GET", "/api/bookings/999", "Bearer " + token);
	}

	private int call(String method, String path, String authorization) {
		var request = mvc.method(HttpMethod.valueOf(method)).uri(path).contentType(MediaType.APPLICATION_JSON);
		if (authorization != null) {
			request.header("Authorization", authorization);
		}
		return request.exchange().getResponse().getStatus();
	}

	/** Signs with the given key, so the test does not depend on the application's own encoder. */
	private static String token(String secret, Instant issuedAt) {
		var encoder = new SecurityConfig().jwtEncoder(properties(secret));
		return new TokenService(encoder, properties(secret), Clock.fixed(issuedAt, ZoneOffset.UTC)).create(1, Role.USER);
	}

	private static SecurityProperties properties(String secret) {
		return new SecurityProperties(secret, Duration.ofMinutes(30), 5, Duration.ofMinutes(15), "", "");
	}

	private static String encode(String text) {
		return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
	}

}
