package com.seatlock.repository;

import com.seatlock.entity.Seat;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SeatRepository extends JpaRepository<Seat, Long> {
    List<Seat> findByEventIdOrderById(Long eventId);

    @Query(value = "SELECT * FROM seats WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Seat> findByIdForUpdate(@Param("id") Long id);
}
