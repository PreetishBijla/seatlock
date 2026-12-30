package com.seatlock.service;

import com.seatlock.dto.*;
import com.seatlock.entity.*;
import com.seatlock.exception.*;
import com.seatlock.repository.*;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingService {

    private final BookingRepository bookings;
    private final SeatRepository seats;
    private final Duration holdTtl;

    public BookingService(BookingRepository bookings, SeatRepository seats,
                          @Value("${seatlock.hold-ttl:PT5M}") Duration holdTtl) {
        this.bookings = bookings;
        this.seats = seats;
        this.holdTtl = holdTtl;
    }

    @Transactional
    public HoldResult hold(HoldRequest request, String key) {
        Optional<Booking> existing = bookings.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            Booking previous = existing.get();
            if (!previous.getUserId().equals(request.getUserId())
                    || !previous.getSeatId().equals(request.getSeatId())) {
                throw new ConflictException("Idempotency-Key was already used for a different request");
            }
            return new HoldResult(toResponse(previous), true);
        }

        Seat seat = seats.findById(request.getSeatId())
                .orElseThrow(() -> new NotFoundException("Seat not found: " + request.getSeatId()));
        if (seat.getStatus() != SeatStatus.AVAILABLE) {
            throw new ConflictException("Seat is not available");
        }
        seat.setStatus(SeatStatus.HELD);
        Booking booking = bookings.save(new Booking(
                request.getUserId(), seat.getId(), key, Instant.now().plus(holdTtl)));
        return new HoldResult(toResponse(booking), false);
    }

    private BookingResponse toResponse(Booking b) {
        return new BookingResponse(b.getId(), b.getSeatId(), b.getUserId(), b.getStatus().name(), b.getExpiresAt());
    }
}
