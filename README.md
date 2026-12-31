# SeatLock

[![CI](https://github.com/PreetishBijla/seatlock/actions/workflows/ci.yml/badge.svg)](https://github.com/PreetishBijla/seatlock/actions/workflows/ci.yml)

A seat booking engine designed so that a seat can never be booked twice, even when thousands of users compete for it.

**Stack:** Java 21, Spring Boot 3.5, PostgreSQL 16, Redis 7, Flyway, Testcontainers, k6, Docker Compose.

## Architecture

```mermaid
flowchart LR
  C[Client] --> R[Rate limiter]
  R --> L[Redis seat lock]
  L --> T[(Postgres transaction)]
  W[Payment webhook] --> T
  S[Expiry sweeper] --> T
  P[Outbox publisher] --> T
```

- **Redis lock** (`SET NX PX`, released by a Lua ownership check) turns away competing requests early.
- **Row lock** (`SELECT ... FOR UPDATE`) makes Postgres the source of truth. Holds stay safe if Redis is down.
- **Partial unique index** allows at most one `PENDING` or `CONFIRMED` booking per seat.
- **Idempotency keys** make retried holds and payment webhooks harmless.
- **Transactional outbox** saves the booking, seat and event together. A poller using `FOR UPDATE SKIP LOCKED` publishes events (currently to the log).
- **Lock order** is seats, then bookings, in both the webhook and the sweeper, to avoid deadlocks.
- **Sliding-window rate limit** per IP and per user returns `429` with `Retry-After`.

## API

| Method | Path | Notes |
|---|---|---|
| POST | `/events` | Creates an event and its seats |
| GET | `/events/{id}/seats` | Lists seats and status |
| POST | `/bookings/hold` | Needs `Idempotency-Key`; holds last 5 minutes |
| POST | `/webhooks/payment` | Needs `Idempotency-Key`; confirms a booking |

## Run locally (Windows PowerShell)

Needs JDK 21+ and Docker Desktop.

```powershell
docker compose up -d --wait
.\mvnw.cmd spring-boot:run
```

The app runs on port 28080, Postgres on 25432 and Redis on 25379.

## Tests

```powershell
.\mvnw.cmd test
```

Integration tests start real Postgres and Redis containers, so Docker must be running.

## Spike test

Start the app with a high IP limit, since all virtual users share one address:

```powershell
$env:RATE_LIMIT_IP = "1000000"
.\mvnw.cmd spring-boot:run
```

Then, in a second terminal (needs k6):

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\run-spike.ps1 -Vus 2000
```

### Results: virtual users competing for 10 seats

| Metric | 2,000 users | 5,000 users |
|---|---|---|
| Confirmed bookings | 10 | 10 |
| Double-bookings | 0 | 0 |
| Successful requests per second (burst) | ~900 | ~1,150 |
| p95 latency, successful requests | 429 ms | 1.48 s |
| p99 latency, successful requests | 455 ms | 1.56 s |
| 95% of users finished within | 0.73 s | 3.02 s |
| Retries | 21 | 1,071 |

Single runs lasting a few seconds, with k6, the app and both databases on one PC. These are not sustained-throughput figures. Latency is per request and leaves out the wait between retries.

## Limitations

- No authentication: `userId` is trusted and webhook signatures are not verified.
- A payment arriving after a hold expires is rejected; refunds are not handled.
- Events are logged rather than sent to a message broker.
