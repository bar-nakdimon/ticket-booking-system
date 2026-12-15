# Ticket Booking System

[![CI](https://github.com/bar-nakdimon/ticket-booking-system/actions/workflows/ci.yml/badge.svg)](https://github.com/bar-nakdimon/ticket-booking-system/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-E76F00?logo=openjdk&logoColor=white)
![Spring Boot 4.2](https://img.shields.io/badge/Spring_Boot-4.2-6DB33F?logo=springboot&logoColor=white)
![PostgreSQL 17](https://img.shields.io/badge/PostgreSQL-17-4169E1?logo=postgresql&logoColor=white)
![Redis 8](https://img.shields.io/badge/Redis-8-FF4438?logo=redis&logoColor=white)
![Kafka 4.2](https://img.shields.io/badge/Kafka-4.2-231F20?logo=apachekafka&logoColor=white)

A ticket booking backend in Java and Spring Boot, built for the moment when everyone wants the same seat.

Thousands of users can click on one seat, and exactly one of them gets it. Payments run in the background, survive a crash, and never charge twice.

<img src="docs/images/demo.jpg" alt="Ticket Booking System – demo page" width="100%">

**Watch it in action** – Alice and Bob ask for the same seat at the same moment:


---

## Table of Contents

- [Overview](#overview)
- [Features](#features)
- [Architecture](#architecture)
- [Tech Stack](#tech-stack)
- [Benchmark Results](#benchmark-results)
- [Project Structure](#project-structure)
- [Setup and Running](#setup-and-running)
- [API Documentation (Swagger)](#api-documentation-swagger)
- [Testing](#testing)
- [Application Flow](#application-flow)
- [Known Limits](#known-limits)

---

## Overview

Saving a booking is the easy part of selling tickets. The hard part is what happens when two people click the same seat, when a payment request arrives twice, or when the application crashes halfway.

A booking goes through these steps:

1. The user holds up to six seats for ten minutes
2. Redis rejects requests for seats that are already taken, before they reach the database
3. PostgreSQL makes the final decision, so only one request can win a seat
4. The payment is saved together with its Kafka message, and the card is charged in the background
5. The seats become sold, or are released if the user did not pay in time

---

## Features

- **No double booking** – one conditional `UPDATE` checks and takes the seat in a single step
- **Holds that expire** – unpaid seats are released automatically after ten minutes
- **Background payments** with Kafka, including retries and a dead letter queue
- **Transactional Outbox** – a crash between PostgreSQL and Kafka cannot lose a payment
- **Idempotent payments** – a double click or a repeated message charges the card once
- **Automatic refund** if the hold expired while the card was being charged
- **Fair limit** of six tickets per user and event, even with parallel requests
- **Keeps working without Redis** – slower, but still correct
- **JWT authentication** with user and administrator roles, and a limit on login attempts
- **Interactive demo page** that uses the real API

---

## Architecture

```mermaid
flowchart LR
    Web["Demo Page<br/>HTML · CSS · JavaScript"] -->|"HTTP + JWT"| API
    subgraph APP["Spring Boot application"]
        API["REST API<br/>Spring Security"] --> BOOK["Booking<br/>holds · limits · expiry"]
        API --> PAY["Payments<br/>outbox · charging · refunds"]
    end
    BOOK -->|"1. already taken?"| R[("Redis")]
    BOOK -->|"2. take the seat"| DB[("PostgreSQL")]
    PAY -->|"payment + message"| DB
    PAY <-->|"payment messages"| K[["Kafka"]]
```

The system is a **modular monolith**: one application with a package for each business area.

- **PostgreSQL** – the source of truth. It decides who gets each seat.
- **Redis** – rejects most losing requests early and caches event lists. It is never the only guard against double booking.
- **Kafka** – carries payment messages, so a slow payment provider does not keep the user waiting.
- **Payment provider** – simulated inside the application. No real money is involved.

### How double booking is prevented

The check and the change are one statement, so there is no gap between them:

```sql
UPDATE tickets SET status = 'HELD' WHERE id = ? AND status = 'AVAILABLE'
```

If two requests compete, the second one waits for the first, finds that the seat is no longer available, and changes 0 rows. The user gets `409 Conflict`.

### Life of a booking

```mermaid
stateDiagram-v2
    direction LR
    [*] --> HOLD: seats reserved
    HOLD --> PAID: card charged
    HOLD --> CANCELLED: user cancelled
    HOLD --> EXPIRED: not paid in time
```

---

## Tech Stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot, Spring Data JPA |
| Security | Spring Security, JWT, BCrypt |
| Database | PostgreSQL, Flyway (schema migrations) |
| Cache and fast rejection | Redis, with a Lua script that holds several seats together |
| Messaging | Kafka |
| API documentation | Swagger UI / OpenAPI |
| Testing | JUnit 5, Mockito, Testcontainers |
| Containerization | Docker Compose |
| CI | GitHub Actions – builds and runs all tests on every push |
| Demo page | HTML, CSS, JavaScript, served by the same application |

---

## Benchmark Results

| Test | Alternative | This project |
|---|---|---|
| 5,000 attempts to buy 500 tickets | Up to **5,000** "sold" (check, then save) | **500** sold |
| Rejecting 5,000 late requests | 5.5 s (PostgreSQL only) | **0.2 s** (with Redis) |
| Holding 5,000 different tickets, two runs | 3.3 / 2.6 s (pessimistic lock) | **2.3 / 1.8 s** (conditional `UPDATE`) |

Everything ran on one laptop, so the numbers compare approaches and do not predict production speed.

Redis also has a price: a *successful* hold and cancellation took about 10% to 25% longer with it, and up to 45% in earlier runs. It pays off when most requests are rejected, as in a popular sale.

Full details: [locking approaches compared](docs/locking-comparison.md)

---

## Project Structure

```
ticket-booking-system/
├── src/main/java/com/barnakdimon/ticketbooking/
│   ├── events/             # Venues, seats, events and tickets
│   ├── booking/            # Holds, expiry, limit per user, Redis gate
│   ├── payments/           # Payment requests, charging, refunds
│   ├── messaging/          # Outbox and Kafka settings
│   ├── notifications/      # Reacts when a booking is paid
│   ├── users/              # User accounts
│   ├── security/           # Login, tokens, permissions
│   ├── common/             # Errors, cache and clock
│   └── demo/               # Demo data, only in the dev profile
├── src/main/resources/
│   ├── db/migration/       # Database schema (Flyway)
│   └── static/             # Demo page
├── src/test/               # Tests and benchmarks
├── docs/                   # Locking comparison, images
├── .github/workflows/      # CI
└── docker-compose.yml      # PostgreSQL, Redis and Kafka for local development
```

---

## Setup and Running

### Prerequisites

- [JDK 21](https://adoptium.net/temurin/releases/?version=21)
- [Docker Desktop](https://www.docker.com/products/docker-desktop/), running

Maven is downloaded automatically.

### Step 1 — Clone the repository

```bash
git clone https://github.com/bar-nakdimon/ticket-booking-system.git
cd ticket-booking-system
```

### Step 2 — Start PostgreSQL, Redis and Kafka

```bash
docker compose up -d --wait
```

### Step 3 — Start the application

On Windows (PowerShell):

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

On macOS and Linux:

```bash
./mvnw spring-boot:run "-Dspring-boot.run.profiles=dev"
```

Then open **[http://localhost:8080](http://localhost:8080)**. A demo event and two users are ready.

### Stopping

Press `Ctrl+C`, and then:

```bash
docker compose down
```

<details>
<summary><b>Settings</b> — running without the demo, and simulating failed payments</summary>

<br>

The `dev` profile needs no settings. Without it, use environment variables:

| Variable | Meaning |
|---|---|
| `JWT_SECRET` | Required, at least 32 bytes. Signs the login tokens |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Create the first administrator at startup |

To see payments fail, set `payments.mock-result` to `DECLINE` or `UNAVAILABLE` in [`application.properties`](src/main/resources/application.properties).

</details>

---

## API Documentation (Swagger)

Once the application is running, the interactive docs are at [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html).

Protected endpoints need a token: log in through `/api/auth/login`, click **Authorize** and paste the token. The demo administrator is `admin@example.com` / `admin-password`.

<details>
<summary><b>All endpoints</b></summary>

<br>

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| POST | `/api/auth/register` | — | Create an account |
| POST | `/api/auth/login` | — | Log in, get a JWT |
| GET | `/api/events` | — | List events |
| GET | `/api/events/{id}/tickets` | — | List the tickets of an event |
| POST | `/api/venues` | Admin | Create a venue with its seats |
| POST | `/api/events` | Admin | Create an event and its tickets |
| POST | `/api/bookings` | JWT | Hold tickets |
| GET | `/api/bookings` | JWT | List the user's latest bookings |
| GET | `/api/bookings/{id}` | JWT | Get one of the user's bookings |
| POST | `/api/bookings/{id}/pay` | JWT | Pay, with an `Idempotency-Key` header |
| POST | `/api/bookings/{id}/cancel` | JWT | Cancel a hold |

</details>

---

## Testing

165 tests run on every push, against real PostgreSQL, Redis and Kafka containers.

| Area | Covers |
|---|---|
| Booking | Parallel requests for the same seat, deadlocks, the limit per user, expiry |
| Payments | Duplicate requests and messages, crashes in the middle, refunds, retries |
| Redis and Kafka | Services that are down or do not answer |
| Security | Login, tokens, who may call each endpoint |
| Database | The rules that the schema enforces by itself |
| End to end | The complete path from login to a paid booking |

The main safeguards were also removed one at a time, to confirm that a test fails without them.

With Docker running:

```bash
./mvnw verify
```

On Windows, use `.\mvnw.cmd verify`.

---

## Application Flow

### Step 1 — Choose, reserve and pay

Choose seats on the map and reserve them. They are yours for ten minutes, and the payment finishes in the background.

<img src="docs/images/step-choose.png" alt="Two seats are chosen" width="32%"> <img src="docs/images/step-hold.png" alt="The seats are on hold, with a timer" width="32%"> <img src="docs/images/step-paid.png" alt="The booking is paid" width="32%">

### Step 2 — Pay twice, get charged once

The same payment request is sent twice, as if the user double-clicked. Both answers show the same payment.

<img src="docs/images/pay-twice.png" alt="Two requests return the same payment number" width="60%">

### Step 3 — Follow the requests

The page shows every request it sent and the answer from the server, including the `409 Conflict` of the user who lost the race.

<img src="docs/images/live-requests.png" alt="A list of requests with their status and time" width="100%">

---

## Known Limits

This is a portfolio project. Before going online it would need HTTPS, password reset and email verification, a real payment provider, cleanup of old outbox messages, and paging of long lists. Until then it accepts connections only from the local machine.

---

Built by **Bar Nakdimon** · [LinkedIn](https://www.linkedin.com/in/bar-nakdimon/) · [GitHub](https://github.com/bar-nakdimon)
