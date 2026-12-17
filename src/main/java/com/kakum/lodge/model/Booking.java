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

    /** A new or updated booking, which is always confirmed. */
    public Booking(Long id, Long cabinId, LocalDate checkIn, LocalDate checkOut,
                   int guests, String guestName, String phone) {
        this(id, cabinId, checkIn, checkOut, guests, guestName, phone, BookingStatus.CONFIRMED);
    }

    public Booking(Long id, Long cabinId, LocalDate checkIn, LocalDate checkOut,
                   int guests, String guestName, String phone, BookingStatus status) {
        this.id = id;
        this.cabinId = cabinId;
        this.checkIn = checkIn;
        this.checkOut = checkOut;
        this.guests = guests;
        this.guestName = guestName;
        this.phone = phone;
        this.status = status;
    }

    /** The same booking, cancelled. Bookings are immutable, so this returns a copy. */
    public Booking cancelled() {
        return new Booking(id, cabinId, checkIn, checkOut, guests, guestName, phone, BookingStatus.CANCELLED);
    }

    public boolean isConfirmed() { return status == BookingStatus.CONFIRMED; }

    public Long getId() { return id; }
    public Long getCabinId() { return cabinId; }
    public LocalDate getCheckIn() { return checkIn; }
    public LocalDate getCheckOut() { return checkOut; }
    public int getGuests() { return guests; }
    public String getGuestName() { return guestName; }
    public String getPhone() { return phone; }
    public BookingStatus getStatus() { return status; }
}
