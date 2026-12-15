# Ticket Booking System

A backend where many users compete for the same seats without double booking.

**Status:** in development. The project skeleton and database schema are in place; the booking API is next.

## Stack

Java 21, Spring Boot, Maven, PostgreSQL, Flyway, Testcontainers, Docker Compose, GitHub Actions.
Redis, Kafka and JWT security are planned for later stages.

## Run locally

Requires JDK 21 and Docker. Maven is downloaded by the wrapper.

```
docker compose up -d --wait
./mvnw spring-boot:run
```

On Windows PowerShell, use `.\mvnw.cmd` instead of `./mvnw`.

## Test

```
./mvnw verify
```

Tests start their own PostgreSQL container, so Docker must be running.