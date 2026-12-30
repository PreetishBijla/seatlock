package com.seatlock.service;

import com.seatlock.entity.BookingStatus;
import com.seatlock.entity.SeatStatus;
import com.seatlock.repository.BookingRepository;
import com.seatlock.repository.SeatRepository;
import java.time.Instant;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ExpiryTransaction {

    private final BookingRepository bookings;
    private final SeatRepository seats;

    public ExpiryTransaction(BookingRepository bookings, SeatRepository seats) {
        this.bookings = bookings;
        this.seats = seats;
    }

    /** Lock order is always seats first, then bookings. The payment webhook must do the same. */
    @Transactional
    public boolean release(Long seatId, Instant now) {
        return seats.findByIdForUpdate(seatId)
                .flatMap(seat -> bookings.findExpiredForUpdate(seatId, now).map(booking -> {
                    booking.setStatus(BookingStatus.EXPIRED);
                    if (seat.getStatus() == SeatStatus.HELD) {
                        seat.setStatus(SeatStatus.AVAILABLE);
                    }
                    return true;
                }))
                .orElse(false);
    }
}
