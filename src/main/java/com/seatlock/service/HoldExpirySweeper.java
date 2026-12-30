package com.seatlock.service;

import com.seatlock.repository.BookingRepository;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class HoldExpirySweeper {

    private static final Logger log = LoggerFactory.getLogger(HoldExpirySweeper.class);

    private final BookingRepository bookings;
    private final ExpiryTransaction expiry;

    public HoldExpirySweeper(BookingRepository bookings, ExpiryTransaction expiry) {
        this.bookings = bookings;
        this.expiry = expiry;
    }

    @Scheduled(fixedDelayString = "${seatlock.sweeper.delay:PT5S}")
    public void sweep() {
        Instant now = Instant.now();
        // One short transaction per seat, so one failure does not block the rest.
        for (Long seatId : bookings.findExpiredSeatIds(now)) {
            try {
                if (expiry.release(seatId, now)) {
                    log.info("Released expired hold on seat {}", seatId);
                }
            } catch (RuntimeException e) {
                log.warn("Could not release seat {}, will retry: {}", seatId, e.getMessage());
            }
        }
    }
}
