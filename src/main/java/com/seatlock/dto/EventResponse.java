package com.seatlock.dto;

import java.time.Instant;

public class EventResponse {

    private final Long id;
    private final String name;
    private final int totalSeats;
    private final Instant startTime;

    public EventResponse(Long id, String name, int totalSeats, Instant startTime) {
        this.id = id;
        this.name = name;
        this.totalSeats = totalSeats;
        this.startTime = startTime;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public int getTotalSeats() { return totalSeats; }
    public Instant getStartTime() { return startTime; }
}
