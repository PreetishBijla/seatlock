package com.seatlock.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "events")
public class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private int totalSeats;
    private Instant startTime;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected Event() { }

    public Event(String name, int totalSeats, Instant startTime) {
        this.name = name;
        this.totalSeats = totalSeats;
        this.startTime = startTime;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getTotalSeats() { return totalSeats; }
    public void setTotalSeats(int totalSeats) { this.totalSeats = totalSeats; }
    public Instant getStartTime() { return startTime; }
    public void setStartTime(Instant startTime) { this.startTime = startTime; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof Event other && id != null && id.equals(other.getId()));
    }

    @Override
    public int hashCode() { return Event.class.hashCode(); }
}
