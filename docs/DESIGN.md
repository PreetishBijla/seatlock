# SeatLock design notes

Short records of the main choices: what was chosen, what else was possible, and what it costs.

## 1. Source of truth: a row lock in PostgreSQL

**Decision.** A hold locks the seat with `SELECT ... FOR UPDATE`, checks it is `AVAILABLE` and changes it inside one transaction.

**Alternatives.** Optimistic locking alone, or serializable isolation.

**Why.** Competing requests for one seat queue up and see the committed result, without retry loops.

**Cost.** Requests for the same seat are serial, and each waiting one holds a database connection. The `version` column stays as a second check.

## 2. Fast rejection: a Redis lock per seat

**Decision.** `SET seat:{id}:lock {requestId} NX PX 5000`, released by a Lua script only if the value still matches. A request blocked by a different idempotency key gets `409` without querying Postgres. A duplicate with the same key waits for the first result.

**Alternatives.** Database locks only.

**Why.** A request that arrives while another user holds the lock never takes a database connection.

**Cost.** A genuine retry that collides with another user's attempt gets `409` and must try again. If Redis is down, requests go straight to the row lock. If the lock expires early, the row lock still protects the seat.

## 3. Invariant: a partial unique index

**Decision.** `bookings (seat_id)` is unique where the status is `PENDING` or `CONFIRMED`.

**Alternatives.** Trust the application's checks.

**Why.** A bug or a direct insert cannot create a second live booking.

**Cost.** A booking must be marked `EXPIRED` before the seat can be held again.

## 4. Idempotency: keys stored on the booking

**Decision.** The hold key and the payment key are unique columns on `bookings`. Reusing a key for a different request returns `409`.

**Alternatives.** A separate table of keys and responses, or keys cached in Redis.

**Why.** The key commits in the same transaction as the change it protects.

**Cost.** A replay returns the booking's current state, which may differ from the first response (for example `EXPIRED`).

## 5. Expiry: a polling sweeper

**Decision.** Every 5 seconds, find overdue holds (up to 100) and release each in its own transaction.

**Alternatives.** Redis key expiry events, or a delayed message queue.

**Why.** The database already holds the expiry time, and a missed run is picked up by the next one.

**Cost.** A seat can stay `HELD` past its expiry until the sweeper reaches it. A payment in that gap is still refused.

## 6. Lock order: seats, then bookings

**Decision.** The webhook and the sweeper both lock the seat row first.

**Alternatives.** Lock in any order and retry on deadlock.

**Why.** With one order, the two cannot deadlock each other.

**Cost.** The webhook must first read the booking's seat ID without a lock.

## 7. Events: a transactional outbox

**Decision.** The event row commits with the booking. A poller reads batches of 50 every 2 seconds using `FOR UPDATE SKIP LOCKED`.

**Alternatives.** Publish directly after the commit, or capture changes from the database log.

**Why.** A crash cannot leave a confirmed booking without its event, and several pollers can skip each other's rows.

**Cost.** Events are delayed. With a real broker, delivery would be at-least-once, so consumers must ignore duplicates.

## 8. Rate limiting: a sliding-window log in Redis

**Decision.** A Lua script keeps request times in a sorted set, allowing 20 holds per IP and 5 per user in 10 seconds by default.

**Alternatives.** Fixed-window counters or a token bucket.

**Why.** No double burst at window edges, and all app instances share one clock and count.

**Cost.** Memory grows with the limit, and the limiter fails open if Redis is down.

## 9. Schema: hand-written Flyway migrations

**Decision.** SQL migrations, with Hibernate set to `validate`.

**Alternatives.** Let Hibernate generate the schema.

**Why.** Partial indexes are written explicitly, and changes are versioned.

**Cost.** Entities and SQL must be kept in step by hand.
