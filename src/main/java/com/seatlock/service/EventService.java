package com.seatlock.service;

import com.seatlock.dto.*;
import com.seatlock.entity.*;
import com.seatlock.exception.NotFoundException;
import com.seatlock.repository.*;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EventService {

    private final EventRepository events;
    private final SeatRepository seats;

    public EventService(EventRepository events, SeatRepository seats) {
        this.events = events;
        this.seats = seats;
    }

    @Transactional
    public EventResponse create(CreateEventRequest request) {
        Event event = events.save(new Event(request.getName(), request.getTotalSeats(), request.getStartTime()));
        List<Seat> generated = new ArrayList<>();
        for (int i = 1; i <= event.getTotalSeats(); i++) {
            generated.add(new Seat(event.getId(), "S" + i));
        }
        seats.saveAll(generated);
        return new EventResponse(event.getId(), event.getName(), event.getTotalSeats(), event.getStartTime());
    }

    @Transactional(readOnly = true)
    public List<SeatResponse> seatsFor(Long eventId) {
        if (!events.existsById(eventId)) {
            throw new NotFoundException("Event not found: " + eventId);
        }
        return seats.findByEventIdOrderById(eventId).stream()
                .map(s -> new SeatResponse(s.getId(), s.getSeatNumber(), s.getStatus().name()))
                .toList();
    }
}
