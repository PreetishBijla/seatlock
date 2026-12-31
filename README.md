# SeatLock

[![CI](https://github.com/PreetishBijla/seatlock/actions/workflows/ci.yml/badge.svg)](https://github.com/PreetishBijla/seatlock/actions/workflows/ci.yml)

A seat booking engine in Java that keeps a seat from being booked twice, even when thousands of users compete for it. It uses a Redis lock, a PostgreSQL row lock and a database constraint.

It is a learning project, not a production system. See [Limitations](#limitations).

## Features

- Create events, list seats, hold a seat and confirm it through a payment webhook
- Redis lock per seat that turns away competing requests before they reach Postgres
- `SELECT ... FOR UPDATE` row lock and a partial unique index as the source of truth
- Idempotency keys, so retried holds and webhooks change nothing twice
- Holds that expire after 5 minutes and are released by a background sweeper
- Transactional outbox with a `FOR UPDATE SKIP LOCKED` publisher
- Sliding-window rate limit per IP and per user
- Testcontainers integration tests in GitHub Actions, and a k6 spike test
- In a k6 test with 5,000 virtual users and 10 seats, exactly 10 bookings were confirmed. See [Load test](#load-test).

## Architecture

```mermaid
flowchart LR
  C[Client] --> R[Rate limiter]
  R --> L[Redis seat lock]
  L --> T[(PostgreSQL)]
  W[Payment webhook] --> T
  S[Expiry sweeper] --> T
  P[Outbox publisher] --> T
```

**Hold:** the request passes the rate limiter, takes the seat's Redis lock, locks the seat row, marks it `HELD` and creates a `PENDING` booking. The Redis lock is released after the commit.

**Payment:** one transaction locks the seat and then the booking, marks them `BOOKED` and `CONFIRMED`, and writes a `BOOKING_CONFIRMED` outbox row.

**Expiry:** every 5 seconds the sweeper marks overdue bookings `EXPIRED` and frees their seats.

## API

| Method | Path | Success | Notes |
|---|---|---|---|
| POST | `/events` | 201 | `name`, `totalSeats` (1 to 10,000), `startTime` |
| GET | `/events/{id}/seats` | 200 | Seats and their status |
| POST | `/bookings/hold` | 201, or 200 on a retry | `userId`, `seatId`; needs `Idempotency-Key` |
| POST | `/webhooks/payment` | 200 | `bookingId`; needs `Idempotency-Key` |

Errors: `400` invalid input, `404` not found, `409` conflict, `429` rate limited, `503` database busy.

## Getting started

You need JDK 21 or newer and Docker. The commands are for PowerShell; on Linux or macOS use `./mvnw`.

```powershell
docker compose up -d --wait      # PostgreSQL on 25432, Redis on 25379
.\mvnw.cmd spring-boot:run       # app on http://localhost:28080
```

## Testing

```powershell
.\mvnw.cmd test
```

Docker must be running. The five tests use real PostgreSQL and Redis containers and cover:

- 50 users competing for one seat
- 20 identical hold requests sharing one booking
- an expired hold being released and refused payment
- a repeated payment webhook creating one outbox event
- the database rejecting a second live booking

## Load test

Every virtual user tries once to hold one of 10 seats, and winners pay. They share one IP address, so raise the limit before starting the app:

```powershell
$env:RATE_LIMIT_IP = "1000000"
.\mvnw.cmd spring-boot:run
```

In a second terminal (needs k6):

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\run-spike.ps1 -Vus 2000
```

| Metric | 2,000 users | 5,000 users |
|---|---|---|
| Confirmed bookings | 10 | 10 |
| Seats booked twice | 0 | 0 |
| Successful requests per second | ~900 | ~1,150 |
| p95 latency | 429 ms | 1.48 s |
| p99 latency | 455 ms | 1.56 s |
| 95% of users finished within | 0.73 s | 3.02 s |
| Retries | 21 | 1,071 |

These are single runs of a few seconds, with k6, the app and both databases on one Windows PC, so the request rates are burst figures. Throughput and latency cover successful requests; the time spent waiting between retries shows only in the finish time.

## Design decisions

The alternatives and costs behind each choice are in the [design notes](docs/DESIGN.md).

## Limitations

- No authentication: `userId` is trusted and webhook signatures are not checked
- A payment after a hold expires is rejected, and refunds are not handled
- No endpoint to cancel a hold or a booking
- Outbox events are logged, not sent to a message broker
- The rate limiter lets requests through if Redis is down
- Behind a proxy, all clients would share one IP limit

## License

[MIT](LICENSE)
