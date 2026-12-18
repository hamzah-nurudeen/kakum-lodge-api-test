package com.kakum.lodge.dto;

import java.util.List;

/**
 * Whether a cabin is free for {@code [from, to)}. {@code bookedRanges} are the confirmed stays overlapping the
 * period, dates only, never who holds them; {@code quote} is what the period would cost, free or not.
 */
public record AvailabilityResponse(boolean available, List<DateRange> bookedRanges, QuoteResponse quote) {}
