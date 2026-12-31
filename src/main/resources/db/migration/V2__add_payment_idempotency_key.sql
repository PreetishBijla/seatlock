ALTER TABLE bookings ADD COLUMN payment_idempotency_key VARCHAR(128) UNIQUE;
