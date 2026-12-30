package com.seatlock.service;

import com.seatlock.dto.BookingResponse;
import com.seatlock.dto.HoldRequest;
import com.seatlock.dto.HoldResult;
import com.seatlock.entity.Booking;
import com.seatlock.entity.Seat;
import com.seatlock.entity.SeatStatus;
import com.seatlock.exception.ConflictException;
import com.seatlock.exception.NotFoundException;
import com.seatlock.repository.BookingRepository;
import com.seatlock.repository.SeatRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Layer 2: the database transaction, which is the source of truth. */
@Component
public class HoldTransaction {

    private final BookingRepository bookings;
    private final SeatRepository seats;
    private final Duration holdTtl;

    public HoldTransaction(BookingRepository bookings, SeatRepository seats,
                           @Value("${seatlock.hold-ttl:PT5M}") Duration holdTtl) {
        this.bookings = bookings;
        this.seats = seats;
        this.holdTtl = holdTtl;
    }

    @Transactional(readOnly = true)
    public Optional<HoldResult> findReplay(HoldRequest request, String key) {
        return replay(request, key);
    }

    @Transactional
    public HoldResult hold(HoldRequest request, String key) {
        Seat seat = seats.findByIdForUpdate(request.getSeatId())
                .orElseThrow(() -> new NotFoundException("Seat not found: " + request.getSeatId()));

        // Checked after the row lock, so a booking committed while we waited is visible.
        Optional<HoldResult> previous = replay(request, key);
        if (previous.isPresent()) {
            return previous.get();
        }
        if (seat.getStatus() != SeatStatus.AVAILABLE) {
            throw new ConflictException("Seat is not available");
        }
        seat.setStatus(SeatStatus.HELD);
        // Truncated to Postgres precision, so a replay returns exactly the same timestamp.
        Instant expiresAt = Instant.now().plus(holdTtl).truncatedTo(ChronoUnit.MICROS);
        Booking booking = bookings.save(new Booking(request.getUserId(), seat.getId(), key, expiresAt));
        return new HoldResult(toResponse(booking), false);
    }

    private Optional<HoldResult> replay(HoldRequest request, String key) {
        return bookings.findByIdempotencyKey(key).map(previous -> {
            if (!previous.getUserId().equals(request.getUserId())
                    || !previous.getSeatId().equals(request.getSeatId())) {
                throw new ConflictException("Idempotency-Key was already used for a different request");
            }
            return new HoldResult(toResponse(previous), true);
        });
    }

    private BookingResponse toResponse(Booking b) {
        return new BookingResponse(b.getId(), b.getSeatId(), b.getUserId(), b.getStatus().name(), b.getExpiresAt());
    }
}
