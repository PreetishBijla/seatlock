package com.seatlock.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String userId;
    private Long seatId;
    @Enumerated(EnumType.STRING)
    private BookingStatus status;
    private String idempotencyKey;
    private Instant expiresAt;
    private String paymentIdempotencyKey;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected Booking() { }

    public Booking(String userId, Long seatId, String idempotencyKey, Instant expiresAt) {
        this.userId = userId;
        this.seatId = seatId;
        this.idempotencyKey = idempotencyKey;
        this.expiresAt = expiresAt;
        this.status = BookingStatus.PENDING;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public Long getSeatId() { return seatId; }
    public void setSeatId(Long seatId) { this.seatId = seatId; }
    public BookingStatus getStatus() { return status; }
    public void setStatus(BookingStatus status) { this.status = status; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public String getPaymentIdempotencyKey() { return paymentIdempotencyKey; }
    public void setPaymentIdempotencyKey(String paymentIdempotencyKey) { this.paymentIdempotencyKey = paymentIdempotencyKey; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof Booking other && id != null && id.equals(other.getId()));
    }

    @Override
    public int hashCode() { return Booking.class.hashCode(); }
}
