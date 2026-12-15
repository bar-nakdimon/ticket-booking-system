# Ticket Booking System

A backend where many users compete for the same seats without double booking.

**Status:** in development. Booking, Redis and payments through Kafka work. Security is next.

## Stack

Java 21, Spring Boot, Maven, PostgreSQL, Spring Data JPA, Flyway, Redis, Kafka, Swagger/OpenAPI,
Testcontainers, Docker Compose, GitHub Actions. JWT security is planned for the last stage.

## Run locally

Requires JDK 21 and Docker. Maven is downloaded by the wrapper.

```
docker compose up -d --wait
./mvnw spring-boot:run "-Dspring-boot.run.profiles=dev"
```

The `dev` profile creates two demo users and prints their ids in the log. Then open
<http://localhost:8080/swagger-ui.html>, create a venue and an event, and hold tickets by sending a
demo user's id in the `X-User-Id` header.

To pay, also send any unique text in the `Idempotency-Key` header. Payment finishes in the background, so read
the booking a moment later to see the result. Set `payments.mock-result` to `DECLINE` or `UNAVAILABLE` to see failures.

There is no authentication yet, so the application accepts connections from this machine only.

On Windows PowerShell, use `.\mvnw.cmd` instead of `./mvnw`.

## Test

```
./mvnw verify
```

Tests start their own PostgreSQL, Redis and Kafka containers, so Docker must be running.

## Documentation

- [Locking approaches compared](docs/locking-comparison.md)
