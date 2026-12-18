package com.kakum.lodge.model;

import java.time.Instant;

/**
 * One entry in a booking's history: what happened, when, and the full booking as it stood afterwards.
 * Events are only ever appended, never edited or removed. Booking is immutable, so the snapshot can't change later.
 */
public class BookingEvent {
    private final Long bookingId;
    private final BookingEventType type;
    private final Instant at;
    private final Booking snapshot;

    public BookingEvent(Long bookingId, BookingEventType type, Instant at, Booking snapshot) {
        this.bookingId = bookingId;
        this.type = type;
        this.at = at;
        this.snapshot = snapshot;
    }

    public Long getBookingId() { return bookingId; }
    public BookingEventType getType() { return type; }
    public Instant getAt() { return at; }
    public Booking getSnapshot() { return snapshot; }
}
