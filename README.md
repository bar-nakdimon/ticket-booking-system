# Ticket Booking System

A backend where many users compete for the same seats without double booking.

**Status:** in development. The booking flow works, is tested under concurrency and uses Redis to reduce database load.
Kafka is next.

## Stack

Java 21, Spring Boot, Maven, PostgreSQL, Spring Data JPA, Flyway, Redis, Swagger/OpenAPI,
Testcontainers, Docker Compose, GitHub Actions. Kafka and JWT security are planned for later stages.

## Run locally

Requires JDK 21 and Docker. Maven is downloaded by the wrapper.

```
docker compose up -d --wait
./mvnw spring-boot:run "-Dspring-boot.run.profiles=dev"
```

The `dev` profile creates two demo users and prints their ids in the log. Then open
<http://localhost:8080/swagger-ui.html>, create a venue and an event, and hold tickets by sending a
demo user's id in the `X-User-Id` header.

There is no authentication yet, so the application accepts connections from this machine only.

On Windows PowerShell, use `.\mvnw.cmd` instead of `./mvnw`.

## Test

```
./mvnw verify
```

Tests start their own PostgreSQL and Redis containers, so Docker must be running.

## Documentation

- [Locking approaches compared](docs/locking-comparison.md)
