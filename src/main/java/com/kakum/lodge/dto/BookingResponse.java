package com.kakum.lodge.dto;

import com.kakum.lodge.model.BookingStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** nightlyPrices and totalPrice are the price the booking was made at, not today's rate. */
public record BookingResponse(Long id, Long cabinId, LocalDate checkIn, LocalDate checkOut,
                              int guests, String guestName, String phone, BookingStatus status,
                              List<NightlyPriceResponse> nightlyPrices, BigDecimal totalPrice) {
}
