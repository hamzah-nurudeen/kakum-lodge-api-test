package com.kakum.lodge.dto;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/**
 * The body of POST /api/cabins/{cabinId}/bookings. The cabin comes from the path, never from here. Every rule that
 * needs only the request is checked here; rules that need the cabin (it exists, it sleeps enough guests, the dates
 * are free) are checked by the service.
 */
@CheckOutAfterCheckIn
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
