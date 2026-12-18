package com.kakum.lodge.dto;

import com.kakum.lodge.model.BookingEventType;

import java.time.Instant;

/** One history entry: what happened, when, and the booking as it stood afterwards. */
public record BookingEventResponse(BookingEventType type, Instant at, BookingResponse booking) {}
