package com.seatlock.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;

public class CreateEventRequest {

    @NotBlank @Size(max = 200)
    private String name;
    @Min(1) @Max(10000)
    private int totalSeats;
    @NotNull @Future
    private Instant startTime;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getTotalSeats() { return totalSeats; }
    public void setTotalSeats(int totalSeats) { this.totalSeats = totalSeats; }
    public Instant getStartTime() { return startTime; }
    public void setStartTime(Instant startTime) { this.startTime = startTime; }
}
