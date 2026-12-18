package com.kakum.lodge.dto;

import java.time.LocalDate;

/** A stay's dates, check-out exclusive. Used to report clashes without exposing who holds them. */
public record DateRange(LocalDate checkIn, LocalDate checkOut) {}
