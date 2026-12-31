package com.seatlock.repository;

import com.seatlock.entity.Booking;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    Optional<Booking> findByIdempotencyKey(String idempotencyKey);

    @Query(value = "SELECT seat_id FROM bookings WHERE status = 'PENDING' AND expires_at <= :now "
            + "ORDER BY expires_at LIMIT 100", nativeQuery = true)
    List<Long> findExpiredSeatIds(@Param("now") Instant now);

    @Query(value = "SELECT * FROM bookings WHERE seat_id = :seatId AND status = 'PENDING' "
            + "AND expires_at <= :now FOR UPDATE", nativeQuery = true)
    Optional<Booking> findExpiredForUpdate(@Param("seatId") Long seatId, @Param("now") Instant now);

    Optional<Booking> findByPaymentIdempotencyKey(String paymentIdempotencyKey);

    @Query(value = "SELECT seat_id FROM bookings WHERE id = :id", nativeQuery = true)
    Optional<Long> findSeatIdById(@Param("id") Long id);

    @Query(value = "SELECT * FROM bookings WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);
}
