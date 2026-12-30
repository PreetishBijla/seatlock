package com.seatlock.dto;

import java.time.Instant;

public class BookingResponse {

    private final Long bookingId;
    private final Long seatId;
    private final String userId;
    private final String status;
    private final Instant expiresAt;

    public BookingResponse(Long bookingId, Long seatId, String userId, String status, Instant expiresAt) {
        this.bookingId = bookingId;
        this.seatId = seatId;
        this.userId = userId;
        this.status = status;
        this.expiresAt = expiresAt;
    }

    public Long getBookingId() { return bookingId; }
    public Long getSeatId() { return seatId; }
    public String getUserId() { return userId; }
    public String getStatus() { return status; }
    public Instant getExpiresAt() { return expiresAt; }
}
