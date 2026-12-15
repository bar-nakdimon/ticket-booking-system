<div align="center">

# Ticket Booking System

**One seat. Thousands of clicks. One winner.**

A ticket booking backend in Java and Spring Boot, built for the moment when everyone wants the same seat.

[![CI](https://github.com/bar-nakdimon/ticket-booking-system/actions/workflows/ci.yml/badge.svg)](https://github.com/bar-nakdimon/ticket-booking-system/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-6d28d9)
![Spring Boot 4.2](https://img.shields.io/badge/Spring_Boot-4.2-6d28d9)
![PostgreSQL 17](https://img.shields.io/badge/PostgreSQL-17-6d28d9)
![Redis 8](https://img.shields.io/badge/Redis-8-6d28d9)
![Kafka 4.2](https://img.shields.io/badge/Kafka-4.2-6d28d9)

[Run it](#run-it) · [How it works](#how-it-works) · [Technologies](#technologies) · [Benchmarks](#benchmark-results)

<img src="docs/images/demo.jpg" alt="The demo page: a concert, a seat map, and a booking that is on hold" width="900">

</div>

## What it does

Users browse events, hold seats for ten minutes, and pay. Saving a booking is the easy part. The project is about what
happens when things go wrong:

| What can go wrong | What the system does |
|---|---|
| Two people click the same seat at the same moment | Exactly one gets it. The other gets `409 Conflict` |
| A user double-clicks **Pay**, or the network retries | One payment and one charge |
| The application crashes during a payment | The payment is already saved, and continues after a restart |
| The hold expires while the card is being charged | The seat is released and the charge is refunded |
| One user tries to grab the whole venue | Six tickets per event at most, even with parallel requests |
| Redis goes down | Booking continues, only slower |

### See it happen

Alice and Bob ask for the same seat at the same moment. These are real answers from the API:

<div align="center">
</div>

## Run it

You need **JDK 21** and **Docker**, which must be running. Maven is downloaded automatically.

```bash
git clone https://github.com/bar-nakdimon/ticket-booking-system.git
cd ticket-booking-system
docker compose up -d --wait
```

Then start the application on Windows (PowerShell):

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

Or on macOS and Linux:

```bash
./mvnw spring-boot:run "-Dspring-boot.run.profiles=dev"
```

Open **<http://localhost:8080>**. An event and two users are ready, so you can reserve seats, pay, and run the race.

To stop, press `Ctrl+C` and run `docker compose down`.

<details>
<summary><b>Use the API directly, with Swagger</b></summary>

<br>

Open <http://localhost:8080/swagger-ui.html>:

1. Log in as the demo administrator (`admin@example.com` / `admin-password`), click **Authorize** and paste the token.
2. Create a venue and an event.
3. Register a regular user, log in, and replace the token.
4. Hold a ticket and pay, with any unique text as the `Idempotency-Key`. The payment finishes in the background, so read
   the booking a moment later to see `PAID`.

</details>

<details>
<summary><b>Settings</b></summary>

<br>

The `dev` profile needs no settings. Without it, use environment variables:

| Variable | Meaning |
|---|---|
| `JWT_SECRET` | Required, at least 32 bytes. Signs the login tokens |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Create the first administrator at startup |

To see payments fail, set `payments.mock-result` to `DECLINE` or `UNAVAILABLE` in
[application.properties](src/main/resources/application.properties).

</details>

## How it works

```mermaid
flowchart LR
    U([User]) -->|hold seats| R{Redis<br>already taken?}
    R -->|yes| X[409 Conflict]
    R -->|no| P[(PostgreSQL<br>conditional UPDATE)]
    P -->|someone was faster| X
    P -->|success| H[On hold<br>for 10 minutes]
    H -->|pay| O[(Payment + message<br>in one transaction)]
    H -->|not paid in time| E[Expired<br>seats released]
    O --> K[[Kafka]]
    K --> C[Charge the card]
    C --> D[Paid<br>seats sold]
```

**PostgreSQL decides who gets a seat.** The check and the change are one statement, so there is no gap between them:

```sql
UPDATE tickets SET status = 'HELD' WHERE id = ? AND status = 'AVAILABLE'
```

If two requests compete, the second one waits, finds that the seat is no longer available, and changes 0 rows.

**Redis keeps the crowd away from the database.** For a popular event most requests fail, and Redis rejects most of those
before they reach PostgreSQL. It is never the only guard.

**A payment cannot get lost.** The payment and its Kafka message are saved in one database transaction, and the message is
sent afterwards (the *Transactional Outbox* pattern). Failed charges are retried and then moved to a dead letter queue.

**Retries are safe.** A repeated request or message is recognized by its key and status, so the card is charged once.

## Technologies

| Technology | Why it is here |
|---|---|
| **Java 21, Spring Boot** | The application and its REST API |
| **PostgreSQL** | The source of truth. Decides who gets each seat |
| **Spring Data JPA** | Access to the database |
| **Flyway** | Versioned changes to the database schema |
| **Redis** | Rejects requests for taken seats, caches event lists, counts login attempts |
| **Kafka** | Processes payments in the background, with retries |
| **Spring Security, JWT** | Login, and separate permissions for users and administrators |
| **JUnit 5, Mockito, Testcontainers** | Tests against real PostgreSQL, Redis and Kafka |
| **Docker Compose** | Starts the three services with one command |
| **GitHub Actions** | Builds and runs all the tests on every push |
| **Swagger / OpenAPI** | Documents the API and lets you try it |

The demo page is plain HTML, CSS and JavaScript, served by the same application.

## Benchmark results

Each approach was compared side by side on the same laptop. The numbers compare approaches and do not predict production speed.

| Test | Alternative | This project |
|---|---|---|
| 5,000 attempts to buy 500 tickets | Up to **5,000** "sold" (check, then save) | **500** sold |
| Rejecting 5,000 late requests | 5.5 s (PostgreSQL only) | **0.2 s** (with Redis) |
| Holding 5,000 different tickets, two runs | 3.3 / 2.6 s (pessimistic lock) | **2.3 / 1.8 s** (conditional UPDATE) |

Redis has a price: a *successful* hold and cancellation took about 10% to 25% longer with it, and up to 45% in earlier runs.
It pays off when most requests are rejected, as in a popular sale.

Method and full numbers: [locking approaches](docs/locking-comparison.md).

## API

| Method | Path | Who | What |
|---|---|---|---|
| `POST` | `/api/auth/register` | Everyone | Create a user |
| `POST` | `/api/auth/login` | Everyone | Get a token |
| `GET` | `/api/events` | Everyone | List events |
| `GET` | `/api/events/{id}/tickets` | Everyone | List the tickets of an event |
| `POST` | `/api/venues` | Administrator | Create a venue with its seats |
| `POST` | `/api/events` | Administrator | Create an event and its tickets |
| `POST` | `/api/bookings` | User | Hold tickets |
| `GET` | `/api/bookings` | User | List my latest bookings |
| `GET` | `/api/bookings/{id}` | User | Show one of my bookings |
| `POST` | `/api/bookings/{id}/pay` | User | Pay, with an `Idempotency-Key` header |
| `POST` | `/api/bookings/{id}/cancel` | User | Cancel a hold |

## Project structure

One application, with a package for each business area (a *modular monolith*):

```
src/main/java/com/barnakdimon/ticketbooking
├── events          venues, seats, events and tickets
├── booking         holds, expiry, the limit per user, the Redis gate
├── payments        payment requests, charging, refunds
├── messaging       the outbox and the Kafka settings
├── notifications   the message after a booking is paid
├── users           user accounts
├── security        login, tokens, permissions
├── common          errors, cache and clock
└── demo            demo data, only in the dev profile

src/main/resources
├── db/migration    the database schema (Flyway)
└── static          the demo page
```

## Tests

```bash
./mvnw verify
```

On Windows, use `.\mvnw.cmd verify`. Docker must be running.

165 tests cover races between parallel requests, duplicate messages, crashes in the middle of a payment, and Redis or Kafka
that stop answering. The main safeguards were also removed one at a time, to confirm that a test fails without them.

## Known limits

This is a portfolio project, and payments are simulated. Before going online it would need HTTPS, password reset and email
verification, a real payment provider, cleanup of old outbox messages, and paging of long lists. Until then it accepts
connections only from the local machine.

---

<div align="center">

Built by **Bar Nakdimon** · [LinkedIn](https://www.linkedin.com/in/bar-nakdimon/) · [GitHub](https://github.com/bar-nakdimon)

</div>
