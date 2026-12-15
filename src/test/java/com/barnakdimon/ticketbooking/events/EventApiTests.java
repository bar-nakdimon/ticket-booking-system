package com.barnakdimon.ticketbooking.events;

import static org.assertj.core.api.Assertions.assertThat;

import com.barnakdimon.ticketbooking.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class EventApiTests extends ApiTestSupport {

	@Test
	void createsVenueWithAllSeats() {
		var result = post("/api/venues", """
				{"name": "Main Hall", "city": "Tel Aviv",
				 "sections": [{"name": "A", "rows": 2, "seatsPerRow": 3}, {"name": "B", "rows": 1, "seatsPerRow": 4}]}""");

		assertThat(result).hasStatus(HttpStatus.CREATED).bodyJson().extractingPath("$.seatCount").isEqualTo(10);
	}

	@Test
	void createsOneAvailableTicketPerSeatOfTheEventsVenue() {
		createVenue(5);
		long eventId = createEvent(createVenue(3));

		var result = mvc.get().uri("/api/events/{id}/tickets", eventId).exchange();

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.length()").isEqualTo(3);
		assertThat(result).bodyJson().extractingPath("$[0].status").isEqualTo("AVAILABLE");
		assertThat(result).bodyJson().extractingPath("$[0].price").isEqualTo(99.90);
		assertThat(result).bodyJson().extractingPath("$[2].seatNumber").isEqualTo(3);
	}

	@Test
	void listsEventsWithVenue() {
		createEvent(createVenue(1));

		var result = mvc.get().uri("/api/events").exchange();

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$[0].venueName").isEqualTo("Main Hall");
	}

	@Test
	void reportsInvalidFields() {
		var result = post("/api/venues", """
				{"name": "", "city": "Tel Aviv", "sections": [{"name": "A", "rows": 1, "seatsPerRow": 1}]}""");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).bodyJson().extractingPath("$.errors.name").isNotNull();
	}

	@Test
	void rejectsRepeatedSectionNames() {
		var result = post("/api/venues", """
				{"name": "Main Hall", "city": "Tel Aviv",
				 "sections": [{"name": "A", "rows": 1, "seatsPerRow": 1}, {"name": "A", "rows": 1, "seatsPerRow": 1}]}""");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void rejectsEventInThePast() {
		var result = post("/api/events", """
				{"venueId": %d, "name": "Concert", "startsAt": "2020-01-01T18:00:00Z", "ticketPrice": 10}"""
			.formatted(createVenue(1)));

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
	}

	/** These pass validation, and only PostgreSQL refuses them. */
	@Test
	void rejectsValuesThatTheDatabaseCannotStore() {
		assertThat(post("/api/events", """
				{"venueId": %d, "name": "Concert", "startsAt": "+999999-01-01T00:00:00Z", "ticketPrice": 10}"""
			.formatted(createVenue(1)))).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(post("/api/venues", """
				{"name": "a\\u0000", "city": "Tel Aviv", "sections": [{"name": "A", "rows": 1, "seatsPerRow": 1}]}"""))
			.hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.detail")
			.isEqualTo("The request contains an invalid value");
	}

	@Test
	void returnsNotFoundForUnknownEventOrVenue() {
		assertThat(mvc.get().uri("/api/events/999999/tickets")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(post("/api/events", """
				{"venueId": 999999, "name": "Concert", "startsAt": "2099-01-01T18:00:00Z", "ticketPrice": 10}"""))
			.hasStatus(HttpStatus.NOT_FOUND);
	}

}
