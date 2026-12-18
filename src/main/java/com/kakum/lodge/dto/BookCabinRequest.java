package com.kakum.lodge.dto;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** The body of POST /api/cabins/{cabinId}/bookings. The cabin comes from the path, never from here. */
public record BookCabinRequest(
        @NotNull @FutureOrPresent LocalDate checkIn,
        @NotNull LocalDate checkOut,
        @Min(1) int guests,
        @NotBlank String guestName,
        @NotBlank String phone) {

    public BookingRequest forCabin(Long cabinId) {
        return new BookingRequest(cabinId, checkIn, checkOut, guests, guestName, phone);
    }
}
