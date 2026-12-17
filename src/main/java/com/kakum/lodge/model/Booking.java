package com.kakum.lodge.model;

import java.time.LocalDate;

public class Booking {
    private final Long id;
    private final Long cabinId;
    private final LocalDate checkIn;
    private final LocalDate checkOut;
    private final int guests;
    private final String guestName;
    private final String phone;
    private final BookingStatus status;
    private final Quote quote;

    /** A new or updated booking: confirmed, and not yet priced (see {@link #priced}). */
    public Booking(Long id, Long cabinId, LocalDate checkIn, LocalDate checkOut,
                   int guests, String guestName, String phone) {
        this(id, cabinId, checkIn, checkOut, guests, guestName, phone, BookingStatus.CONFIRMED, null);
    }

    public Booking(Long id, Long cabinId, LocalDate checkIn, LocalDate checkOut,
                   int guests, String guestName, String phone, BookingStatus status, Quote quote) {
        this.id = id;
        this.cabinId = cabinId;
        this.checkIn = checkIn;
        this.checkOut = checkOut;
        this.guests = guests;
        this.guestName = guestName;
        this.phone = phone;
        this.status = status;
        this.quote = quote;
    }

    /** The same booking, cancelled. Bookings are immutable, so this returns a copy. */
    public Booking cancelled() {
        return new Booking(id, cabinId, checkIn, checkOut, guests, guestName, phone, BookingStatus.CANCELLED, quote);
    }

    /** The same booking, carrying the price it was quoted at. */
    public Booking priced(Quote quote) {
        return new Booking(id, cabinId, checkIn, checkOut, guests, guestName, phone, status, quote);
    }

    public boolean isConfirmed() { return status == BookingStatus.CONFIRMED; }

    /**
     * Whether this booking blocks a stay in the given cabin from {@code from} to {@code to}.
     * Check-out is exclusive, so a stay may start on the day this one ends. A cancelled booking blocks nothing.
     */
    public boolean blocks(Long cabinId, LocalDate from, LocalDate to) {
        return isConfirmed()
                && this.cabinId.equals(cabinId)
                && this.checkIn.isBefore(to)
                && from.isBefore(this.checkOut);
    }

    public Long getId() { return id; }
    public Long getCabinId() { return cabinId; }
    public LocalDate getCheckIn() { return checkIn; }
    public LocalDate getCheckOut() { return checkOut; }
    public int getGuests() { return guests; }
    public String getGuestName() { return guestName; }
    public String getPhone() { return phone; }
    public BookingStatus getStatus() { return status; }
    public Quote getQuote() { return quote; }
}
