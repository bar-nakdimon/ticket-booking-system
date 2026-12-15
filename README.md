# Ticket Booking System

A backend where many users compete for the same seats without double booking.

The hard part of selling tickets is not saving a booking. It is what happens when two people click the same seat at the
same moment, when a payment is delivered twice, or when the application crashes halfway. This project is built around
those cases, and tests them.

![The demo page: a seat map, a race between two users, and the requests that the page sent](docs/images/demo.jpg)

## How a booking works

```mermaid
flowchart LR
    U[User] -->|hold tickets| R{Redis:<br>already taken?}
    R -->|yes| X[409 Conflict]
    R -->|no| P[(PostgreSQL:<br>conditional UPDATE)]
    P -->|0 rows changed| X
    P -->|held for 10 minutes| H[Booking: HOLD]
    H -->|pay| O[(Payment + outbox<br>in one transaction)]
    O --> K[[Kafka]]
    K --> C[Charge the card]
    C --> D[Booking: PAID<br>Tickets: SOLD]
    H -->|not paid in time| E[Booking: EXPIRED<br>Tickets released]
```

- **PostgreSQL decides who gets a ticket.** The check and the change are one statement, so only one request can win.
- **Redis only saves work.** It rejects most losing requests before they reach the database. If it fails, booking still works.
- **Payments survive crashes.** The payment and its message are saved together (Transactional Outbox) and sent to Kafka afterwards.
- **Nobody can take the whole venue.** A user can have up to six tickets per event, even with many requests at once.
- **Retries do not charge twice.** Duplicate requests and messages are recognized, and a charge for an expired booking is refunded.

## Measured results

Measured on one laptop, so they compare approaches and do not predict production speed.

| Question | Result |
|---|---|
| Does a simple "check, then save" double book? | Yes: the same 500 tickets were "sold" up to 5,000 times |
| Conditional UPDATE or explicit locking? | About 30% less time when users want different tickets |
| What does Redis save? | 5,000 rejected requests: about 0.2 s instead of 5.5 s, with no database access |
| What does Redis cost? | A successful hold and cancellation is about 10% to 25% slower, and was up to 45% slower in earlier runs |

Details: [locking comparison](docs/locking-comparison.md).

## Stack

Java 21, Spring Boot, Spring Security (JWT), Spring Data JPA, PostgreSQL, Flyway, Redis, Kafka, Swagger/OpenAPI, JUnit 5,
Mockito, Testcontainers, Docker Compose, GitHub Actions.

It is a modular monolith: one application with a package per business area (`events`, `booking`, `payments`, `users`,
`notifications`, `security`). The demo page is plain HTML, CSS and JavaScript, served by the same application.

## Run locally

Requires JDK 21 and Docker. Maven is downloaded by the wrapper.

```
docker compose up -d --wait
./mvnw spring-boot:run "-Dspring-boot.run.profiles=dev"
```

On Windows PowerShell, use `.\mvnw.cmd` instead of `./mvnw`.

Then open <http://localhost:8080>. The demo page has an event and two users ready: reserve seats, pay, and let both users race for
the same seat. Everything on it uses the real API.

To use the API directly, open <http://localhost:8080/swagger-ui.html>:

1. Log in as the demo administrator (`admin@example.com` / `admin-password`), and paste the token after clicking **Authorize**.
2. Create a venue and an event.
3. Register a regular user, log in, and replace the token.
4. Hold a ticket and pay, with any unique text as the `Idempotency-Key`. Payment finishes in the background, so read the
   booking a moment later to see `PAID`.

To see failures, set `payments.mock-result` to `DECLINE` or `UNAVAILABLE` in `application.properties`.

Without the `dev` profile, set `JWT_SECRET` (at least 32 bytes), and `ADMIN_EMAIL` and `ADMIN_PASSWORD` to create the first
administrator.

## Test

```
./mvnw verify
```

Docker must be running: the tests start real PostgreSQL, Redis and Kafka containers. They cover races between parallel
transactions, duplicate messages, crashes, and Redis and Kafka that stop answering.

## Known limits

This is a portfolio project, not a production system. Before going online it would need HTTPS, password reset and email
verification, a real payment provider, cleanup of old outbox messages, and paging of long lists. Until then, it accepts connections only from the
local machine.

## Documentation

- [Locking approaches compared](docs/locking-comparison.md)
