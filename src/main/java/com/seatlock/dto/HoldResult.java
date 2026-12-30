package com.seatlock.dto;


public class HoldResult {

    private final BookingResponse booking;
    private final boolean replayed;

    public HoldResult(BookingResponse booking, boolean replayed) {
        this.booking = booking;
        this.replayed = replayed;
    }

    public BookingResponse getBooking() { return booking; }
    public boolean isReplayed() { return replayed; }
}
