package com.seatlock.service;

import com.seatlock.dto.HoldRequest;
import com.seatlock.dto.HoldResult;
import com.seatlock.exception.ConflictException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Not transactional on purpose: the Redis lock must be released only after
 * the database transaction has committed.
 */
@Service
public class BookingService {

    private static final long DUPLICATE_WAIT_NANOS = 5_000_000_000L;

    private final HoldTransaction transaction;
    private final SeatLockService locks;

    public BookingService(HoldTransaction transaction, SeatLockService locks) {
        this.transaction = transaction;
        this.locks = locks;
    }

    public HoldResult hold(HoldRequest request, String key) {
        Optional<HoldResult> existing = transaction.findReplay(request, key);
        if (existing.isPresent()) {
            return existing.get();
        }

        String requestId = key + "|" + UUID.randomUUID();
        long deadline = System.nanoTime() + DUPLICATE_WAIT_NANOS;
        while (System.nanoTime() < deadline) {
            if (locks.tryAcquire(request.getSeatId(), requestId)) {
                try {
                    return transaction.hold(request, key);
                } finally {
                    locks.release(request.getSeatId(), requestId);
                }
            }
            // Read the holder before the database: it commits first and unlocks second.
            String holder = locks.holder(request.getSeatId());
            Optional<HoldResult> replay = transaction.findReplay(request, key);
            if (replay.isPresent()) {
                return replay.get();
            }
            if (holder != null && !sameKey(holder, key)) {
                break;
            }
            // A duplicate of this request is in flight: wait for its result.
            pause();
        }
        throw new ConflictException("Seat is not available");
    }

    private boolean sameKey(String holder, String key) {
        int separator = holder.lastIndexOf('|');
        return separator >= 0 && holder.substring(0, separator).equals(key);
    }

    private void pause() {
        try {
            Thread.sleep(25);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ConflictException("Request interrupted");
        }
    }
}
