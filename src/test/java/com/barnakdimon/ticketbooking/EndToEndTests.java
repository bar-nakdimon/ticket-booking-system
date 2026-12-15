package com.barnakdimon.ticketbooking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.List;
import java.util.concurrent.Callable;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/** The main story of the project, as a client sees it: real HTTP, and no access to the database. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
		properties = { "security.jwt-secret=test-key-that-is-at-least-32-bytes-long",
				"security.admin-email=admin@example.com", "security.admin-password=admin-password" })
class EndToEndTests {

	@LocalServerPort
	private int port;

	private final HttpClient http = HttpClient.newHttpClient();

	@Test
	void twoUsersCompeteForATicketAndTheWinnerPays() throws Exception {
		String admin = login("admin@example.com", "admin-password");
		int venue = read(post(admin, "/api/venues", """
				{"name": "Main Hall", "city": "Tel Aviv", "sections": [{"name": "A", "rows": 1, "seatsPerRow": 1}]}"""),
				"$.id");
		int event = read(post(admin, "/api/events", """
				{"venueId": %d, "name": "Concert", "startsAt": "2099-01-01T18:00:00Z", "ticketPrice": 100}"""
			.formatted(venue)), "$.id");
		int ticket = read(get(null, "/api/events/" + event + "/tickets"), "$[0].id");

		String alice = registerAndLogin("alice@example.com");
		String bob = registerAndLogin("bob@example.com");
		String request = "{\"ticketIds\": [%d]}".formatted(ticket);
		List<Callable<HttpResponse<String>>> holds = List.of(() -> post(alice, "/api/bookings", request),
				() -> post(bob, "/api/bookings", request));
		var responses = Concurrently.run(holds).stream().map(Concurrently.Outcome::value).toList();

		assertThat(responses).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(201, 409);
		boolean aliceWon = responses.getFirst().statusCode() == 201;
		String winner = aliceWon ? alice : bob;
		String loser = aliceWon ? bob : alice;
		String booking = "/api/bookings/" + read(responses.get(aliceWon ? 0 : 1), "$.id");

		assertThat(get(loser, booking).statusCode()).isEqualTo(404);
		assertThat(post(loser, booking + "/pay", "").statusCode()).isEqualTo(404);
		assertThat(post(winner, booking + "/pay", "").statusCode()).isEqualTo(202);

		await().untilAsserted(() -> {
			assertThat(this.<String>read(get(winner, booking), "$.status")).isEqualTo("PAID");
			assertThat(this.<String>read(get(null, "/api/events/" + event + "/tickets"), "$[0].status"))
				.isEqualTo("SOLD");
		});
		assertThat(post(loser, "/api/bookings", request).statusCode()).isEqualTo(409);
	}

	private String registerAndLogin(String email) throws Exception {
		String json = "{\"email\": \"%s\", \"password\": \"user-password\"}".formatted(email);
		assertThat(post(null, "/api/auth/register", json).statusCode()).isEqualTo(201);
		return login(email, "user-password");
	}

	private String login(String email, String password) throws Exception {
		return read(post(null, "/api/auth/login", "{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password)),
				"$.token");
	}

	private HttpResponse<String> get(String token, String path) throws Exception {
		return send(token, request(path).GET());
	}

	private HttpResponse<String> post(String token, String path, String json) throws Exception {
		return send(token,
				request(path).header("Content-Type", "application/json")
					.header("Idempotency-Key", "key-for-" + path)
					.POST(BodyPublishers.ofString(json)));
	}

	private HttpRequest.Builder request(String path) {
		return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
	}

	private HttpResponse<String> send(String token, HttpRequest.Builder request) throws Exception {
		if (token != null) {
			request.header("Authorization", "Bearer " + token);
		}
		return http.send(request.build(), BodyHandlers.ofString());
	}

	private <T> T read(HttpResponse<String> response, String path) {
		assertThat(response.statusCode()).as(response.body()).isBetween(200, 299);
		return JsonPath.read(response.body(), path);
	}

}
