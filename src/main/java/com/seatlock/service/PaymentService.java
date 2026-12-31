package com.seatlock.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seatlock.dto.BookingResponse;
import com.seatlock.entity.Booking;
import com.seatlock.entity.BookingStatus;
import com.seatlock.entity.OutboxEvent;
import com.seatlock.entity.Seat;
import com.seatlock.entity.SeatStatus;
import com.seatlock.exception.ConflictException;
import com.seatlock.exception.NotFoundException;
import com.seatlock.repository.BookingRepository;
import com.seatlock.repository.OutboxEventRepository;
import com.seatlock.repository.SeatRepository;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService {

    private final BookingRepository bookings;
    private final SeatRepository seats;
    private final OutboxEventRepository outbox;
    private final ObjectMapper mapper;

    public PaymentService(BookingRepository bookings, SeatRepository seats,
                          OutboxEventRepository outbox, ObjectMapper mapper) {
        this.bookings = bookings;
        this.seats = seats;
        this.outbox = outbox;
        this.mapper = mapper;
    }

    /** Booking, seat and outbox row commit together or not at all. */
    @Transactional
    public BookingResponse confirm(Long bookingId, String key) {
        // Read only the seat id first, so the lock order stays seats, then bookings.
        Long seatId = bookings.findSeatIdById(bookingId)
                .orElseThrow(() -> new NotFoundException("Booking not found: " + bookingId));
        Seat seat = seats.findByIdForUpdate(seatId)
                .orElseThrow(() -> new NotFoundException("Seat not found: " + seatId));
        Booking booking = bookings.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new NotFoundException("Booking not found: " + bookingId));

        if (key.equals(booking.getPaymentIdempotencyKey())) {
            return toResponse(booking);
        }
        Optional<Booking> other = bookings.findByPaymentIdempotencyKey(key);
        if (other.isPresent()) {
            throw new ConflictException("Idempotency-Key was already used for a different booking");
        }
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            throw new ConflictException("Booking is already confirmed");
        }
        if (booking.getStatus() != BookingStatus.PENDING || !booking.getExpiresAt().isAfter(Instant.now())) {
            throw new ConflictException("Hold has expired");
        }

        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setPaymentIdempotencyKey(key);
        seat.setStatus(SeatStatus.BOOKED);
        String payload = mapper.createObjectNode()
                .put("bookingId", booking.getId())
                .put("seatId", seatId)
                .put("userId", booking.getUserId())
                .toString();
        outbox.save(new OutboxEvent(booking.getId(), "BOOKING_CONFIRMED", payload));
        return toResponse(booking);
    }

    private BookingResponse toResponse(Booking b) {
        return new BookingResponse(b.getId(), b.getSeatId(), b.getUserId(), b.getStatus().name(), b.getExpiresAt());
    }
}
